{% if cookiecutter.google_services_json -%}
package org.beeware.android;

import android.content.Intent;
import android.net.Uri;

import androidx.lifecycle.Lifecycle;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import org.json.JSONObject;

import java.util.Map;
import java.util.UUID;

/**
 * Receives push messages for Toga's push API.
 *
 * Firebase calls onMessageReceived for a message that arrives while the app is in
 * the foreground. This service shows the message's notification, as Toga does for
 * alarms, and passes the message to the app. A message with a notification that
 * arrives while the app is in the background is shown by Firebase itself.
 *
 * A tap on either kind of notification opens MainActivity with the message's data
 * as extras, and the message's ID in the google.message_id extra.
 *
 * The app registers by calling register(). Firebase then calls onRegistered with
 * the app's installation ID, which servers send messages to, even if the app was
 * already registered.
 * AndroidManifest.xml turns on Firebase's installation ID mode, which replaces the
 * deprecated registration tokens.
 *
 * This file is only compiled into apps that use push messages; it's empty otherwise.
 */
public class PushService extends FirebaseMessagingService {
    // The intent extra that carries a message's ID. Firebase uses the same name.
    private static final String MESSAGE_ID = "google.message_id";

    /**
     * Registers the app for push messages.
     */
    public static void register() {
        FirebaseMessaging.getInstance().register().addOnFailureListener(e -> {
            // Task listeners run on the main thread.
            MainActivity activity = MainActivity.singletonThis;
            if (activity != null && !activity.isDestroyed()) {
                activity.userCode("onPushRegistrationFailed", e.getMessage());
            }
        });
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        String id = message.getMessageId();
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
        Map<String, String> data = message.getData();

        String title = null;
        String body = null;
        RemoteMessage.Notification notification = message.getNotification();
        if (notification != null) {
            title = notification.getTitle();
            body = notification.getBody();

            Intent tap = new Intent(this, MainActivity.class);
            tap.setData(Uri.fromParts("toga-push", id, null));
            for (Map.Entry<String, String> entry : data.entrySet()) {
                tap.putExtra(entry.getKey(), entry.getValue());
            }
            tap.putExtra(MESSAGE_ID, id);
            AlarmReceiver.postNotification(this, id, tap, title, body, "NORMAL");
        }

        // Firebase calls this on a background thread; Python runs on the main thread.
        // A data-only message can arrive while the app is in the background, but
        // only messages that arrive in the foreground are passed to the app.
        String finalTitle = title;
        String finalBody = body;
        String json = new JSONObject(data).toString();
        MainActivity activity = MainActivity.singletonThis;
        if (activity != null) {
            activity.runOnUiThread(() -> {
                if (
                    !activity.isDestroyed()
                    && activity.getLifecycle().getCurrentState().isAtLeast(
                        Lifecycle.State.STARTED
                    )
                ) {
                    activity.userCode("onPush", finalTitle, finalBody, json);
                }
            });
        }
    }

    @Override
    public void onRegistered(String installationId) {
        MainActivity activity = MainActivity.singletonThis;
        if (activity != null) {
            activity.runOnUiThread(() -> {
                if (!activity.isDestroyed()) {
                    activity.userCode("onPushRegistered", installationId);
                }
            });
        }
    }
}
{%- endif %}
