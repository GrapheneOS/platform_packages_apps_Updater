package app.seamlessupdate.client;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

public class CheckForUpdatesPreference extends Preference {
    private boolean inProgress = false;

    public CheckForUpdatesPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setInProgress(final boolean inProgress) {
        if (this.inProgress != inProgress) {
            this.inProgress = inProgress;
            // Ignore taps while busy to avoid queueing another run behind the current one
            setSelectable(!inProgress);
            notifyChanged();
        }
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        holder.findViewById(R.id.progress).setVisibility(inProgress ? View.VISIBLE : View.GONE);
    }
}
