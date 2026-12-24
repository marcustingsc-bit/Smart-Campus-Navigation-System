# Optional announcement function

This folder pairs the supplied [Node.js package](package.json) with its [Firestore trigger](index.js). The JavaScript file was renamed to match the package entry point. It is not part of the XAMPP document root.

The function is an alternative to the [PHP notification endpoint](../AdminWebsite_Xampp/api/push-announcement.php). Use only one sender for a given announcement to avoid duplicates. Review the project, region, permissions, notification recipients and runtime before any test deployment. No Firebase deployment configuration or credentials are included. The Android navigation flow does not require this function.
