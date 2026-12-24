'use strict';

// Deploy this on the server (Firebase Cloud Functions), NOT inside the Android app.
// Published announcements trigger public FCM topic notifications automatically.
const {onDocumentWritten} = require('firebase-functions/v2/firestore');
const {initializeApp} = require('firebase-admin/app');
const {getMessaging} = require('firebase-admin/messaging');
initializeApp();

exports.pushCampusAnnouncement = onDocumentWritten(
  {
    document: 'announcements/{announcementId}',
    region: 'asia-southeast1', // Change to your Firestore-compatible function location.
    retry: false,
  },
  async (event) => {
    const before = event.data?.before?.exists ? event.data.before.data() : null;
    const after = event.data?.after?.exists ? event.data.after.data() : null;
    if (!after || after.published !== true) return;

    // First publish, a draft being published, or an edit to a published message.
    if (before && before.published === true &&
        before.title === after.title && before.message === after.message) return;

    const title = String(after.title || 'Campus announcement').replace(/\*\*/g, '').trim().slice(0, 140);
    const body = String(after.message || '').replace(/\*\*/g, '').trim().slice(0, 2000);
    if (!title || !body) return;

    const announcementId = String(event.params.announcementId);
    const result = await getMessaging().send({
      topic: 'scns_announcements',
      notification: {title, body},
      data: {type: 'announcement', announcementId},
      android: {
        priority: 'normal',
        notification: {channelId: 'campus_announcements',
          clickAction: 'com.example.smartcampusnavigation.OPEN_NOTIFICATIONS'},
      },
    });
    console.log('Announcement sent to FCM topic', announcementId, result);
  }
);
