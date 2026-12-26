package com.om.finsight.parser;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads recent SMS messages locally from Android's SMS inbox ContentProvider.
 * Requires runtime READ_SMS permission.
 */
public class SmsInboxReader {

    public static final int DEFAULT_MAX_MESSAGES = 200;
    public static final int DATE_FILTERED_MAX_MESSAGES = 500;

    public static final class InboxSmsMessage {
        private final String sender;
        private final String body;
        private final long timestampMillis;

        public InboxSmsMessage(String sender, String body, long timestampMillis) {
            this.sender = sender;
            this.body = body;
            this.timestampMillis = timestampMillis;
        }

        public String getSender() {
            return sender;
        }

        public String getBody() {
            return body;
        }

        public long getTimestampMillis() {
            return timestampMillis;
        }
    }

    private SmsInboxReader() {
    }

    public static List<InboxSmsMessage> readRecentInboxMessages(Context context, int maxMessages) {
        return readInboxMessages(context, maxMessages, null);
    }

    /**
     * Reads inbox messages optionally restricted to those received on or after fromDateStartMillis.
     */
    public static List<InboxSmsMessage> readInboxMessages(
            Context context,
            int maxMessages,
            Long fromDateStartMillis) {
        List<InboxSmsMessage> messages = new ArrayList<>();
        if (context == null || maxMessages <= 0) {
            return messages;
        }

        ContentResolver resolver = context.getContentResolver();
        Uri inboxUri = Telephony.Sms.Inbox.CONTENT_URI;
        String[] projection = new String[]{
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
        };
        String selection = null;
        String[] selectionArgs = null;
        if (fromDateStartMillis != null && fromDateStartMillis > 0) {
            selection = Telephony.Sms.DATE + " >= ?";
            selectionArgs = new String[]{String.valueOf(fromDateStartMillis)};
        }
        String sortOrder = Telephony.Sms.DATE + " DESC";

        Cursor cursor = null;
        try {
            cursor = resolver.query(inboxUri, projection, selection, selectionArgs, sortOrder);
            if (cursor == null) {
                return messages;
            }

            int addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS);
            int bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY);
            int dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE);

            while (cursor.moveToNext() && messages.size() < maxMessages) {
                String sender = addrIdx >= 0 ? cursor.getString(addrIdx) : "";
                String body = bodyIdx >= 0 ? cursor.getString(bodyIdx) : "";
                long dateMillis = dateIdx >= 0 ? cursor.getLong(dateIdx) : System.currentTimeMillis();

                if (body != null && !body.trim().isEmpty()) {
                    messages.add(new InboxSmsMessage(sender, body, dateMillis));
                }
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        return messages;
    }
}
