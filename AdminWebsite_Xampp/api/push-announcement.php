<?php
/**
 * Smart Campus — local XAMPP announcement push endpoint.
 * No Composer/Cloud Functions required. Requires PHP curl + openssl.
 * Security: Firebase ID token signature AND admins/{uid} role verified server-side.
 * Google service-account secret must be outside Apache htdocs.
 */
declare(strict_types=1);
ini_set('display_errors', '0'); // Do not reveal server filesystem paths or private details.

header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: no-referrer');

const PROJECT_ID = 'REPLACE_ME';
const TOPIC = 'scns_announcements';
const CHANNEL = 'campus_announcements';

// With standard XAMPP C:\xampp\htdocs\smartcampus-admin\api this resolves to
// C:\xampp\scns-private\ (OUTSIDE the public htdocs folder).
$privateDirectory = dirname(__DIR__, 3) . DIRECTORY_SEPARATOR . 'scns-private';
$serviceAccountPath = $privateDirectory . DIRECTORY_SEPARATOR . 'firebase-service-account.json';

final class ApiError extends RuntimeException {
    public function __construct(public int $statusCode, string $message) {
        parent::__construct($message);
    }
}

function respond(int $status, array $payload): never {
    http_response_code($status);
    echo json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_INVALID_UTF8_SUBSTITUTE);
    exit;
}

function fail(int $status, string $message): never {
    throw new ApiError($status, $message);
}

function b64url(string $value): string {
    return rtrim(strtr(base64_encode($value), '+/', '-_'), '=');
}

function unb64url(string $value): string {
    if (!preg_match('/^[A-Za-z0-9_-]+$/D', $value)) fail(401, 'Invalid sign-in token.');
    $out = base64_decode(strtr($value, '-_', '+/'), true);
    if ($out === false) fail(401, 'Invalid sign-in token.');
    return $out;
}

function decodeJson(string $text): array {
    $obj = json_decode($text, true);
    if (!is_array($obj)) fail(502, 'Unexpected response from Google services.');
    return $obj;
}

/** HTTPS-only requests; keep TLS certificate checks enabled. */
function httpJson(string $url, string $method = 'GET', array $headers = [], ?array $data = null): array {
    if (!str_starts_with($url, 'https://')) fail(500, 'External API must use HTTPS.');
    if (!extension_loaded('curl')) fail(500, 'PHP curl extension is disabled.');
    $ch = curl_init($url);
    if ($ch === false) fail(500, 'Could not initialize HTTPS.');
    $options = [
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_CUSTOMREQUEST => $method,
        CURLOPT_HTTPHEADER => array_merge(['Accept: application/json'], $headers),
        CURLOPT_CONNECTTIMEOUT => 8,
        CURLOPT_TIMEOUT => 22,
        CURLOPT_FOLLOWLOCATION => false,
        CURLOPT_SSL_VERIFYPEER => true,
        CURLOPT_SSL_VERIFYHOST => 2,
    ];
    if ($data !== null) {
        $options[CURLOPT_POSTFIELDS] = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_THROW_ON_ERROR);
        $options[CURLOPT_HTTPHEADER][] = 'Content-Type: application/json';
    }
    curl_setopt_array($ch, $options);
    $result = curl_exec($ch);
    $status = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE);
    $error = curl_error($ch);
    curl_close($ch);
    if ($result === false) {
        error_log('SCNS push HTTPS request failed: ' . $error);
        fail(502, 'Google services could not be reached. Check XAMPP PHP curl and TLS certificates.');
    }
    $parsed = json_decode((string)$result, true);
    return ['status' => $status, 'data' => is_array($parsed) ? $parsed : [], 'raw' => (string)$result];
}

/** Fetch Firebase Auth public signing certificates; cache them outside htdocs. */
function firebasePublicCerts(string $privateDir, bool $forceRefresh = false): array {
    $cacheFile = $privateDir . DIRECTORY_SEPARATOR . 'firebase-public-certs-cache.json';
    if (!$forceRefresh && is_file($cacheFile) && (time() - (int)filemtime($cacheFile)) < 900) {
        $saved = json_decode((string)file_get_contents($cacheFile), true);
        if (is_array($saved) && count($saved) > 0) return $saved;
    }
    $response = httpJson('https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com');
    if ($response['status'] !== 200 || count($response['data']) === 0) fail(502, 'Unable to validate Firebase login right now.');
    @file_put_contents($cacheFile, json_encode($response['data']), LOCK_EX);
    return $response['data'];
}

/** Verifies the actual Firebase ID token, not just the untrusted token payload. */
function verifyFirebaseToken(string $jwt, string $privateDir): string {
    if (strlen($jwt) > 8192) fail(401, 'Invalid sign-in token.');
    $parts = explode('.', $jwt);
    if (count($parts) !== 3) fail(401, 'Invalid sign-in token.');
    [$headerPart, $payloadPart, $sigPart] = $parts;
    $header = json_decode(unb64url($headerPart), true);
    $payload = json_decode(unb64url($payloadPart), true);
    if (!is_array($header) || !is_array($payload)) fail(401, 'Invalid sign-in token.');
    if (($header['alg'] ?? '') !== 'RS256' || !is_string($header['kid'] ?? null)) fail(401, 'Invalid token signature.');
    $now = time();
    $uid = $payload['sub'] ?? null;
    if (($payload['aud'] ?? '') !== PROJECT_ID ||
        ($payload['iss'] ?? '') !== 'https://securetoken.google.com/' . PROJECT_ID ||
        !is_string($uid) || strlen($uid) < 1 || strlen($uid) > 128 ||
        !is_numeric($payload['exp'] ?? null) || (int)$payload['exp'] <= $now ||
        !is_numeric($payload['iat'] ?? null) || (int)$payload['iat'] > $now ||
        !is_numeric($payload['auth_time'] ?? null) || (int)$payload['auth_time'] > $now) {
        fail(401, 'Firebase login has expired or is invalid. Sign in again.');
    }
    $certs = firebasePublicCerts($privateDir);
    $kid = $header['kid'];
    if (!isset($certs[$kid])) $certs = firebasePublicCerts($privateDir, true);
    if (!isset($certs[$kid]) || !is_string($certs[$kid])) fail(401, 'Unrecognized Firebase signing key.');
    $verified = openssl_verify($headerPart . '.' . $payloadPart, unb64url($sigPart), $certs[$kid], OPENSSL_ALGO_SHA256);
    if ($verified !== 1) fail(401, 'Invalid Firebase token signature.');
    return $uid;
}

function readServiceAccount(string $path): array {
    if (!is_file($path)) fail(503, 'Push not configured: Firebase service account key is missing from C:\\xampp\\scns-private.');
    $json = json_decode((string)file_get_contents($path), true);
    if (!is_array($json) ||
        ($json['type'] ?? '') !== 'service_account' ||
        ($json['project_id'] ?? '') !== PROJECT_ID ||
        empty($json['client_email']) || empty($json['private_key'])) {
        fail(503, 'Firebase service account key is invalid or belongs to another project.');
    }
    return $json;
}

function googleAccessToken(array $serviceAccount): string {
    if (!extension_loaded('openssl')) fail(500, 'PHP openssl extension is disabled.');
    $now = time();
    $header = b64url(json_encode(['alg' => 'RS256', 'typ' => 'JWT'], JSON_THROW_ON_ERROR));
    $claims = b64url(json_encode([
        'iss' => $serviceAccount['client_email'],
        'scope' => 'https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging',
        'aud' => 'https://oauth2.googleapis.com/token',
        'iat' => $now,
        'exp' => $now + 3300,
    ], JSON_THROW_ON_ERROR));
    $unsigned = $header . '.' . $claims;
    $signed = '';
    if (!openssl_sign($unsigned, $signed, $serviceAccount['private_key'], OPENSSL_ALGO_SHA256)) {
        fail(503, 'Unable to sign service account authorization.');
    }
    $assertion = $unsigned . '.' . b64url($signed);
    $ch = curl_init('https://oauth2.googleapis.com/token');
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_POST => true,
        CURLOPT_POSTFIELDS => http_build_query([
            'grant_type' => 'urn:ietf:params:oauth:grant-type:jwt-bearer',
            'assertion' => $assertion,
        ]),
        CURLOPT_HTTPHEADER => ['Content-Type: application/x-www-form-urlencoded'],
        CURLOPT_CONNECTTIMEOUT => 8,
        CURLOPT_TIMEOUT => 22,
        CURLOPT_SSL_VERIFYHOST => 2,
        CURLOPT_SSL_VERIFYPEER => true,
    ]);
    $response = curl_exec($ch);
    $status = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
    $error = curl_error($ch);
    curl_close($ch);
    if ($response === false || $status !== 200) {
        error_log('SCNS OAuth token exchange failed: HTTP ' . $status . ' ' . $error);
        fail(502, 'Google service account authorization failed. Check account and server clock.');
    }
    $json = decodeJson((string)$response);
    if (!is_string($json['access_token'] ?? null)) fail(502, 'Google returned no access token.');
    return $json['access_token'];
}

function firestoreDocument(string $token, string $path): ?array {
    $url = 'https://firestore.googleapis.com/v1/projects/' . PROJECT_ID . '/databases/(default)/documents/' . $path;
    $resp = httpJson($url, 'GET', ['Authorization: Bearer ' . $token]);
    if ($resp['status'] === 404) return null;
    if ($resp['status'] !== 200) {
        error_log('SCNS Firestore read failed, HTTP ' . $resp['status'] . ', path ' . $path);
        fail(502, 'Server could not read Firebase. Check service account permissions.');
    }
    return $resp['data'];
}

function shortUtf8(string $value, int $limit): string {
    if (function_exists('mb_substr')) return mb_substr($value, 0, $limit, 'UTF-8');
    if (function_exists('iconv_substr')) return (string) iconv_substr($value, 0, $limit, 'UTF-8');
    preg_match('/^.{0,' . $limit . '}/us', $value, $match);
    return $match[0] ?? '';
}

function fieldString(?array $doc, string $field): string {
    return trim((string)($doc['fields'][$field]['stringValue'] ?? ''));
}

function fireNotification(string $token, string $announcementId, string $title, string $message): string {
    $payload = ['message' => [
        'topic' => TOPIC,
        'notification' => ['title' => $title, 'body' => $message],
        'data' => ['type' => 'announcement', 'announcementId' => $announcementId],
        'android' => [
            'priority' => 'HIGH',
            'notification' => ['channel_id' => CHANNEL, 'notification_priority' => 'PRIORITY_HIGH'],
        ],
    ]];
    $url = 'https://fcm.googleapis.com/v1/projects/' . PROJECT_ID . '/messages:send';
    $resp = httpJson($url, 'POST', ['Authorization: Bearer ' . $token], $payload);
    if ($resp['status'] !== 200 || !is_string($resp['data']['name'] ?? null)) {
        error_log('SCNS FCM topic send failed: HTTP ' . $resp['status'] . ', code ' . ($resp['data']['error']['status'] ?? 'unknown'));
        fail(502, 'FCM rejected this announcement. Check FCM API and service account permissions.');
    }
    return $resp['data']['name'];
}

try {
    if (($_SERVER['REQUEST_METHOD'] ?? 'GET') !== 'POST') {
        header('Allow: POST');
        fail(405, 'Use POST from the Admin Announcements page.');
    }
    if (!extension_loaded('curl') || !extension_loaded('openssl')) fail(503, 'XAMPP needs PHP curl and openssl extensions.');
    // Same-origin only; never enable wildcard CORS or use the endpoint from an untrusted site.
    if (isset($_SERVER['HTTP_ORIGIN'])) {
        $host = $_SERVER['HTTP_HOST'] ?? '';
        $scheme = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off') ? 'https' : 'http';
        if (!hash_equals($scheme . '://' . $host, (string)$_SERVER['HTTP_ORIGIN'])) fail(403, 'Only the Admin website can send this request.');
    }
    $authHeader = $_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '';
    if ($authHeader === '' && function_exists('getallheaders')) {
        foreach (getallheaders() as $key => $value) {
            if (strcasecmp((string)$key, 'Authorization') === 0) { $authHeader = (string)$value; break; }
        }
    }
    if (!preg_match('/^Bearer (\S+)$/D', $authHeader, $m)) fail(401, 'Sign in as an administrator first.');
    if ((int)($_SERVER['CONTENT_LENGTH'] ?? 0) > 2048) fail(413, 'Request is too large.');
    $input = json_decode((string)file_get_contents('php://input'), true);
    $announcementId = $input['announcementId'] ?? null;
    if (!is_string($announcementId) || !preg_match('/^[a-zA-Z0-9]{1,120}$/D', $announcementId)) {
        fail(400, 'Invalid announcement ID.');
    }
    if (!is_dir($privateDirectory)) fail(503, 'Create the private folder C:\\xampp\\scns-private outside htdocs first.');
    $uid = verifyFirebaseToken($m[1], $privateDirectory);
    $serviceAccount = readServiceAccount($serviceAccountPath);
    $accessToken = googleAccessToken($serviceAccount);

    // Authorize on the server; never trust browser UI role checks or submitted message body.
    $adminDoc = firestoreDocument($accessToken, 'admins/' . rawurlencode($uid));
    if ($adminDoc === null || fieldString($adminDoc, 'role') !== 'admin') fail(403, 'Your Firebase account is not an authorized administrator.');
    $announcement = firestoreDocument($accessToken, 'announcements/' . rawurlencode($announcementId));
    if ($announcement === null || ($announcement['fields']['published']['booleanValue'] ?? false) !== true) {
        fail(400, 'Announcement does not exist or is not published.');
    }
    // Remove plain markdown ** that the current mobile UI renders as literal stars.
    $title = trim(str_replace('**', '', fieldString($announcement, 'title')));
    $body = trim(str_replace('**', '', fieldString($announcement, 'message')));
    if ($title === '' || $body === '') fail(400, 'Published announcement requires a title and message.');
    if (strlen($title) > 400 || strlen($body) > 12000) fail(400, 'Announcement is too long for a push notification.');
    // FCM notification payloads are short; complete text stays in Firestore for the app.
    $title = shortUtf8($title, 120);
    $body = shortUtf8($body, 900);
    $fingerprint = hash('sha256', $announcementId . "\n" . $title . "\n" . $body);

    // The local lock prevents simultaneous duplicate sends and supports retry after errors.
    $stateFile = $privateDirectory . DIRECTORY_SEPARATOR . 'announcement-push-state.json';
    $stateHandle = @fopen($stateFile, 'c+');
    if ($stateHandle === false || !flock($stateHandle, LOCK_EX)) fail(503, 'XAMPP cannot write to the private state folder.');
    $alreadySent = false;
    try {
        rewind($stateHandle);
        $state = json_decode(stream_get_contents($stateHandle) ?: '{}', true);
        if (!is_array($state)) $state = [];
        if (($state[$announcementId]['fingerprint'] ?? '') === $fingerprint) {
            $alreadySent = true;
        } else {
            $messageName = fireNotification($accessToken, $announcementId, $title, $body);
            $state[$announcementId] = ['fingerprint' => $fingerprint, 'sentAt' => gmdate('c'), 'messageName' => $messageName];
            rewind($stateHandle);
            if (!ftruncate($stateHandle, 0) || fwrite($stateHandle, json_encode($state, JSON_UNESCAPED_SLASHES | JSON_THROW_ON_ERROR)) === false) {
                error_log('SCNS warning: FCM sent but state file could not be updated for ' . $announcementId);
                fail(503, 'FCM accepted the message, but the duplicate-prevention file could not be saved.');
            }
            fflush($stateHandle);
        }
    } finally {
        flock($stateHandle, LOCK_UN);
        fclose($stateHandle);
    }
    respond(200, ['ok' => true, 'alreadySent' => $alreadySent, 'message' => $alreadySent
        ? 'This announcement version has already been sent.'
        : 'FCM accepted the announcement for subscribed devices.']);
} catch (ApiError $error) {
    respond($error->statusCode, ['ok' => false, 'error' => $error->getMessage()]);
} catch (Throwable $error) {
    error_log('SCNS Push unexpected server error: ' . $error->getMessage());
    respond(500, ['ok' => false, 'error' => 'Unexpected server error. Check Apache error.log.']);
}
