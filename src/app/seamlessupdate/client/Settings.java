package app.seamlessupdate.client;

import android.net.Network;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.UserManager;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.MenuItem;
import android.app.job.JobInfo;
import android.app.AlertDialog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;
import androidx.preference.Preference;
import androidx.preference.ListPreference;
import androidx.preference.TwoStatePreference;

import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity;
import com.android.settingslib.preference.PreferenceFragment;

import static java.util.Objects.requireNonNull;

public class Settings extends CollapsingToolbarBaseActivity {
    private static final String KEY_CHANNEL = "channel";
    static final String KEY_USE_SECURITY_PREVIEW_CHANNEL = "use_security_preview_channel";
    private static final String KEY_NETWORK_TYPE = "network_type";
    private static final String KEY_BATTERY_NOT_LOW = "battery_not_low";
    private static final String KEY_REQUIRES_CHARGING = "requires_charging";
    private static final String KEY_IDLE_REBOOT = "idle_reboot";
    private static final String KEY_CHECK_FOR_UPDATES = "check_for_updates";
    static final String KEY_WAITING_FOR_REBOOT = "waiting_for_reboot";
    static final String KEY_UPDATE_STATUS = "update_status";
    static final String KEY_UPDATE_STATUS_DETAIL = "update_status_detail";
    static final String KEY_UPDATE_STATUS_TIME = "update_status_time";

    static SharedPreferences getPreferences(final Context context) {
        final Context deviceContext = context.createDeviceProtectedStorageContext();
        return PreferenceManager.getDefaultSharedPreferences(deviceContext);
    }

    static String getChannel(final Context context) {
        String base = getPreferences(context).getString(KEY_CHANNEL,
                context.getString(R.string.channel_default));
        if (shouldUseSecurityPreviewChannel(context)) {
            return base + "-security-preview";
        } else {
            return base;
        }
    }

    static boolean shouldUseSecurityPreviewChannel(final Context context) {
        int val = getPreferences(context).getInt(KEY_USE_SECURITY_PREVIEW_CHANNEL, -1);
        switch (val) {
            case 0:
                return false;
            case 1:
                return true;
            default:
                return false;
        }
    }

    static int getNetworkType(final Context context) {
        return getPreferences(context).getInt(KEY_NETWORK_TYPE,
                Integer.parseInt(context.getString(R.string.network_type_default)));
    }

    static boolean getBatteryNotLow(final Context context) {
        return getPreferences(context).getBoolean(KEY_BATTERY_NOT_LOW,
                Boolean.parseBoolean(context.getString(R.string.battery_not_low_default)));
    }

    static boolean getRequiresCharging(final Context context) {
        return getPreferences(context).getBoolean(KEY_REQUIRES_CHARGING,
                Boolean.parseBoolean(context.getString(R.string.requires_charging_default)));
    }

    static boolean getIdleReboot(final Context context) {
        return getPreferences(context).getBoolean(KEY_IDLE_REBOOT,
                Boolean.parseBoolean(context.getString(R.string.idle_reboot_default)));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UserManager userManager = (UserManager) getSystemService(USER_SERVICE);
        if (!userManager.isSystemUser()) {
            throw new SecurityException("system user only");
        }

        setContentView(R.layout.settings_activity);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        // Closes the activity when the up action is clicked
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    public static class SettingsFragment extends PreferenceFragment
            implements SharedPreferences.OnSharedPreferenceChangeListener {
        private static String TAG = "SettingsFragment";

        private void showAlertDialogForMismatchedNetwork(final Context context, final Network network, final int messageId) {
            new AlertDialog.Builder(context)
                .setTitle(android.R.string.dialog_alert_title)
                .setMessage(messageId)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    final var intent = new Intent(context, Service.class);
                    intent.putExtra(Service.INTENT_EXTRA_IS_USER_INITIATED, true);
                    intent.putExtra(Service.INTENT_EXTRA_NETWORK, network);
                    context.startForegroundService(intent);
                })
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> {})
                .show();
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            getPreferenceManager().setStorageDeviceProtected();
            setPreferencesFromResource(R.xml.settings, rootKey);

            requirePreference(KEY_CHECK_FOR_UPDATES).setOnPreferenceClickListener(pref -> {
                final Context context = requireContext();
                if (!getPreferences(context).getBoolean(KEY_WAITING_FOR_REBOOT, false)) {
                    final ConnectivityManager connectivityManager = context.getSystemService(ConnectivityManager.class);
                    final Network network = connectivityManager.getActiveNetwork();
                    if (network == null) {
                        Log.w(TAG, "checkForUpdates.onClickListener – network will be unavailable");
                    } else {
                        final int networkType = Settings.getNetworkType(context);
                        final NetworkCapabilities networkCapabilities = connectivityManager.getNetworkCapabilities(network);
                        if (networkCapabilities != null && networkType == JobInfo.NETWORK_TYPE_UNMETERED 
                            && !networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
                                showAlertDialogForMismatchedNetwork(context, network, R.string.alert_metered_network);
                                return true;
                        }
                        if (networkCapabilities != null && networkType == JobInfo.NETWORK_TYPE_NOT_ROAMING 
                            && !networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)) {
                                showAlertDialogForMismatchedNetwork(context, network, R.string.alert_roaming_network);
                                return true;
                        }
                    }
                    final var intent = new Intent(context, Service.class);
                    intent.putExtra(Service.INTENT_EXTRA_IS_USER_INITIATED, true);
                    intent.putExtra(Service.INTENT_EXTRA_NETWORK, network);
                    context.startForegroundService(intent);
                }
                return true;
            });

            requirePreference(KEY_NETWORK_TYPE).setOnPreferenceChangeListener((pref, newValue) -> {
                final int value = Integer.parseInt((String) newValue);
                getPreferences(requireContext()).edit().putInt(KEY_NETWORK_TYPE, value).apply();
                if (!getPreferences(requireContext()).getBoolean(KEY_WAITING_FOR_REBOOT, false)) {
                    PeriodicJob.schedule(requireContext());
                }
                return true;
            });

            updateAndReturnSecurityPreviewPreference().setOnPreferenceChangeListener((pref, newValue) -> {
                // This preference is intentionally marked as persistent=false in XML to avoid
                // automatic clobbering of the default value. Handle persistence manually.
                Context context = requireContext();
                SharedPreferences prefs = getPreferences(context);
                boolean res = prefs.edit()
                        .putInt(KEY_USE_SECURITY_PREVIEW_CHANNEL, ((boolean) newValue) ? 1 : 0)
                        .commit();
                if (res) {
                    if (!prefs.getBoolean(KEY_WAITING_FOR_REBOOT, false)) {
                        PeriodicJob.schedule(requireContext());
                    }
                    NotificationHandler.cancelSetSecurityPreviewNotification(requireContext());
                }
                return res;
            });
        }

        private void updateCheckForUpdatesPreference() {
            final CheckForUpdatesPreference checkForUpdates =
                    requirePreference(KEY_CHECK_FOR_UPDATES);
            final SharedPreferences preferences = getPreferences(requireContext());
            final String status = preferences.getString(KEY_UPDATE_STATUS, "");
            final String detail = preferences.getString(KEY_UPDATE_STATUS_DETAIL, null);
            final long time = preferences.getLong(KEY_UPDATE_STATUS_TIME, 0);
            final boolean inProgress = NotificationHandler.isInProgressStatus(status);

            String summary;
            switch (status) {
                case NotificationHandler.STATUS_CHECK:
                    summary = getString(R.string.notification_check_title);
                    break;
                case NotificationHandler.STATUS_DOWNLOAD:
                    summary = getString(R.string.notification_download_title);
                    break;
                case NotificationHandler.STATUS_VERIFY:
                    summary = getString(R.string.notification_verify_title);
                    break;
                case NotificationHandler.STATUS_INSTALL:
                    summary = getString(R.string.notification_install_title);
                    break;
                case NotificationHandler.STATUS_UPDATED:
                    summary = getString(R.string.notification_updated_title) + "\n"
                            + getString(R.string.notification_updated_text, detail);
                    break;
                case NotificationHandler.STATUS_REBOOT:
                    summary = getString(R.string.notification_reboot_title) + "\n"
                            + getString(R.string.notification_reboot_text);
                    break;
                case NotificationHandler.STATUS_FAILED_CHECK:
                    summary = withDetail(R.string.notification_failed_check_title, detail);
                    break;
                case NotificationHandler.STATUS_FAILED_DOWNLOAD:
                    summary = withDetail(R.string.notification_failed_download_title, detail);
                    break;
                case NotificationHandler.STATUS_FAILED_VERIFY:
                    summary = withDetail(R.string.notification_failed_verify_title, detail);
                    break;
                case NotificationHandler.STATUS_FAILED_INSTALL:
                    summary = withDetail(R.string.notification_failed_install_title, detail);
                    break;
                default:
                    summary = getString(R.string.check_for_updates_summary);
            }

            // Show when a finished result happened first, so an old result isn't mistaken for
            // a current one
            if (!inProgress && !status.isEmpty() && time != 0) {
                final CharSequence relativeTime = DateUtils.getRelativeTimeSpanString(time,
                        System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
                summary = getString(R.string.check_for_updates_last_checked, relativeTime)
                        + "\n" + summary;
            }

            checkForUpdates.setSummary(summary);
            checkForUpdates.setInProgress(inProgress);
        }

        private String withDetail(final int titleResId, final String detail) {
            final String title = getString(titleResId);
            return detail == null ? title : title + "\n" + detail;
        }

        private TwoStatePreference updateAndReturnSecurityPreviewPreference() {
            final TwoStatePreference useSecurityPreviewChannel =
                    requirePreference(KEY_USE_SECURITY_PREVIEW_CHANNEL);
            final boolean newChecked = shouldUseSecurityPreviewChannel(requireContext());
            useSecurityPreviewChannel.setChecked(newChecked);
            return useSecurityPreviewChannel;
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
            switch (key) {
                case KEY_CHANNEL:
                case KEY_BATTERY_NOT_LOW:
                case KEY_REQUIRES_CHARGING:
                    if (!getPreferences(requireContext()).getBoolean(KEY_WAITING_FOR_REBOOT, false)) {
                        PeriodicJob.schedule(requireContext());
                    }
                    break;
                case KEY_IDLE_REBOOT:
                    if (!getIdleReboot(requireContext())) {
                        IdleReboot.cancel(requireContext());
                    }
                    break;
                case KEY_UPDATE_STATUS:
                    updateCheckForUpdatesPreference();
                    break;
            }
        }

        @Override
        public void onResume() {
            super.onResume();
            getPreferenceManager().getSharedPreferences().registerOnSharedPreferenceChangeListener(this);
            final ListPreference networkType = (ListPreference) findPreference(KEY_NETWORK_TYPE);
            networkType.setValue(Integer.toString(getNetworkType(requireContext())));
            // User can open updater settings and then open security preview settings from the
            // notification.
            updateAndReturnSecurityPreviewPreference();
            updateCheckForUpdatesPreference();
        }

        @Override
        public void onPause() {
            super.onPause();
            getPreferenceManager().getSharedPreferences().unregisterOnSharedPreferenceChangeListener(this);
        }

        private <T extends Preference> T requirePreference(String key) {
            return requireNonNull(findPreference(key));
        }
    }
}
