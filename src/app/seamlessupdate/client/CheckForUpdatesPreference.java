package app.seamlessupdate.client;

import android.content.Context;
import android.text.format.DateUtils;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import app.seamlessupdate.client.NotificationHandler.UpdateStatus;

public final class CheckForUpdatesPreference extends Preference {
    private boolean inProgress;

    public CheckForUpdatesPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setStatus(@Nullable UpdateStatus status, boolean waitingForReboot) {
        final boolean inProgress = !waitingForReboot && status != null
                && status.state == UpdateStatus.State.IN_PROGRESS;
        setInProgress(inProgress);
        if (waitingForReboot) {
            setTitle(R.string.notification_reboot_title);
            setSummary(R.string.notification_reboot_text);
        } else if (inProgress) {
            setTitle(status.textResId);
            setSummary(null);
        } else {
            setTitle(R.string.check_for_updates_title);
            setSummary(status == null ? getContext().getString(R.string.check_for_updates_summary)
                    : formatResult(status));
        }
        setSelectable(!inProgress && !waitingForReboot);
    }

    private void setInProgress(boolean inProgress) {
        if (this.inProgress != inProgress) {
            this.inProgress = inProgress;
            notifyChanged();
        }
    }

    private String formatResult(UpdateStatus status) {
        final Context context = getContext();
        final String time = DateUtils.formatDateTime(context, status.finishedAt,
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH
                        | DateUtils.FORMAT_SHOW_TIME);
        if (status.state == UpdateStatus.State.UP_TO_DATE) {
            final String channel = NotificationHandler.getChannelName(context, status.detail);
            return context.getString(R.string.check_for_updates_last_checked, time)
                    + "\n" + context.getString(status.textResId, channel);
        }

        final String failure = context.getString(R.string.check_for_updates_last_attempted, time)
                + "\n" + context.getString(status.textResId);
        return status.detail == null || status.detail.isBlank()
                ? failure : failure + "\n" + status.detail;
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        holder.findViewById(R.id.progress).setVisibility(inProgress ? View.VISIBLE : View.GONE);
    }
}
