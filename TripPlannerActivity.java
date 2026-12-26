
package com.example.lakbay;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TripPlannerActivity extends AppCompatActivity {

    public static final String EXTRA_TRIP_ID = "trip_id";

    private EditText etTripTitle;
    private EditText etTripPeople;
    private EditText etTripDetails;
    private EditText etTripInformation;
    private EditText etTripBringItem;

    private TextView txtTripDate;
    private TextView txtTripTime;
    private TextView txtNoTripRecords;

    private LinearLayout draftTripItemsContainer;
    private LinearLayout tripRecordsContainer;

    private SwitchCompat switchTripReminder;

    private MaterialButton btnSaveTrip;
    private MaterialButton btnClearTrip;

    private ScrollView tripPlannerScroll;

    private TripPlanner_DB database;

    private Calendar selectedDateTime;

    private long editingTripId = -1L;
    private long editingCreatedAt = 0L;

    private final ArrayList<TripPlanner_DB.TripItem> draftItems =
            new ArrayList<>();

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private final Runnable cleanupRunnable = this::loadTripRecords;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!AccountSessionManager.enforceAccess(this)) {
            return;
        }

        setContentView(R.layout.activity_trip_planner);

        database = new TripPlanner_DB(this);

        initializeViews();
        initializeDateTime();
        setupListeners();
        loadTripRecords();

        if (savedInstanceState == null) {
            long tripId = getIntent().getLongExtra(EXTRA_TRIP_ID, -1L);

            if (tripId > 0L) {
                TripPlanner_DB.TripPlan trip =
                        database.getTrip(tripId);

                if (trip != null) {
                    editTrip(trip);
                }
            }
        }
    }

    private void initializeViews() {

        tripPlannerScroll = findViewById(R.id.tripPlannerScroll);

        etTripTitle = findViewById(R.id.etTripTitle);
        etTripPeople = findViewById(R.id.etTripPeople);
        etTripDetails = findViewById(R.id.etTripDetails);
        etTripInformation = findViewById(R.id.etTripInformation);
        etTripBringItem = findViewById(R.id.etTripBringItem);

        txtTripDate = findViewById(R.id.btnTripDatePicker);
        txtTripTime = findViewById(R.id.btnTripTimePicker);
        txtNoTripRecords = findViewById(R.id.txtNoTripRecords);

        draftTripItemsContainer =
                findViewById(R.id.draftTripItemsContainer);

        tripRecordsContainer =
                findViewById(R.id.tripRecordsContainer);

        switchTripReminder =
                findViewById(R.id.switchTripReminder);

        btnSaveTrip = findViewById(R.id.btnSaveTrip);
        btnClearTrip = findViewById(R.id.btnClearTrip);

        findViewById(R.id.btnTripPlannerBack).setOnClickListener(
                view -> finish()
        );
    }

    private void initializeDateTime() {

        selectedDateTime = Calendar.getInstance();

        selectedDateTime.add(Calendar.HOUR_OF_DAY, 1);

        selectedDateTime.set(Calendar.SECOND, 0);
        selectedDateTime.set(Calendar.MILLISECOND, 0);
        selectedDateTime.set(Calendar.MINUTE, 0);

        updateDateTimeLabels();
    }

    private void setupListeners() {

        findViewById(R.id.btnTripDatePicker).setOnClickListener(
                view -> showDatePicker()
        );

        findViewById(R.id.btnTripTimePicker).setOnClickListener(
                view -> showTimePicker()
        );

        findViewById(R.id.btnAddTripItem).setOnClickListener(
                view -> addDraftItem()
        );

        btnSaveTrip.setOnClickListener(
                view -> saveTrip()
        );

        btnClearTrip.setOnClickListener(
                view -> clearForm()
        );
    }

    private void showDatePicker() {

        new DatePickerDialog(
                this,
                (picker, year, month, day) -> {

                    selectedDateTime.set(Calendar.YEAR, year);
                    selectedDateTime.set(Calendar.MONTH, month);
                    selectedDateTime.set(Calendar.DAY_OF_MONTH, day);

                    updateDateTimeLabels();
                },
                selectedDateTime.get(Calendar.YEAR),
                selectedDateTime.get(Calendar.MONTH),
                selectedDateTime.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void showTimePicker() {

        new TimePickerDialog(
                this,
                (picker, hour, minute) -> {

                    selectedDateTime.set(Calendar.HOUR_OF_DAY, hour);
                    selectedDateTime.set(Calendar.MINUTE, minute);
                    selectedDateTime.set(Calendar.SECOND, 0);
                    selectedDateTime.set(Calendar.MILLISECOND, 0);

                    updateDateTimeLabels();
                },
                selectedDateTime.get(Calendar.HOUR_OF_DAY),
                selectedDateTime.get(Calendar.MINUTE),
                false
        ).show();
    }

    private void updateDateTimeLabels() {

        SimpleDateFormat dateFormat = new SimpleDateFormat(
                "EEE, MMM dd, yyyy",
                Locale.getDefault()
        );

        SimpleDateFormat timeFormat = new SimpleDateFormat(
                "hh:mm a",
                Locale.getDefault()
        );

        Date date = selectedDateTime.getTime();

        txtTripDate.setText(dateFormat.format(date));
        txtTripTime.setText(timeFormat.format(date));
    }

    private void addDraftItem() {

        String itemName =
                etTripBringItem.getText().toString().trim();

        if (itemName.isEmpty()) {

            etTripBringItem.setError(
                    getString(R.string.trip_item_required)
            );

            return;
        }

        for (TripPlanner_DB.TripItem item : draftItems) {

            if (item.name.equalsIgnoreCase(itemName)) {

                etTripBringItem.setError(
                        getString(R.string.trip_item_duplicate)
                );

                return;
            }
        }

        draftItems.add(
                new TripPlanner_DB.TripItem(itemName, false)
        );

        etTripBringItem.setText("");

        renderDraftItems();
    }

    private void renderDraftItems() {

        draftTripItemsContainer.removeAllViews();

        if (draftItems.isEmpty()) {

            TextView empty = createTextView(
                    getString(R.string.trip_items_empty),
                    12,
                    0xFF65736A
            );

            empty.setPadding(0, dp(5), 0, dp(5));

            draftTripItemsContainer.addView(empty);

            return;
        }

        for (int i = 0; i < draftItems.size(); i++) {

            final int index = i;

            TripPlanner_DB.TripItem item =
                    draftItems.get(i);

            LinearLayout row = new LinearLayout(this);

            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            CheckBox checkBox = new CheckBox(this);

            checkBox.setText(item.name);
            checkBox.setTextColor(0xFF244D35);
            checkBox.setTextSize(13);
            checkBox.setChecked(item.checked);

            LinearLayout.LayoutParams checkParams =
                    new LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                    );

            row.addView(checkBox, checkParams);

            MaterialButton removeButton = createActionButton(
                    R.string.trip_remove_item,
                    0xFF8A514B
            );

            removeButton.setOnClickListener(view -> {
                draftItems.remove(index);
                renderDraftItems();
            });

            row.addView(
                    removeButton,
                    new LinearLayout.LayoutParams(
                            dp(86),
                            dp(34)
                    )
            );

            checkBox.setOnCheckedChangeListener(
                    (buttonView, checked) ->
                            item.checked = checked
            );

            draftTripItemsContainer.addView(row);
        }
    }

    private void saveTrip() {

        String title =
                etTripTitle.getText().toString().trim();

        String peopleText =
                etTripPeople.getText().toString().trim();

        String details =
                etTripDetails.getText().toString().trim();

        String information =
                etTripInformation.getText().toString().trim();

        if (title.isEmpty()) {

            etTripTitle.setError(
                    getString(R.string.trip_title_required)
            );

            etTripTitle.requestFocus();

            return;
        }

        if (peopleText.isEmpty()) {

            etTripPeople.setError(
                    getString(R.string.trip_people_required)
            );

            etTripPeople.requestFocus();

            return;
        }

        int peopleCount;

        try {

            peopleCount = Integer.parseInt(peopleText);

        } catch (NumberFormatException exception) {

            etTripPeople.setError(
                    getString(R.string.trip_people_invalid)
            );

            return;
        }

        if (peopleCount < 1 || peopleCount > 10000) {

            etTripPeople.setError(
                    getString(R.string.trip_people_invalid)
            );

            return;
        }

        if (details.isEmpty()) {

            etTripDetails.setError(
                    getString(R.string.trip_details_required)
            );

            etTripDetails.requestFocus();

            return;
        }

        long eventAt =
                selectedDateTime.getTimeInMillis();

        boolean reminderEnabled =
                switchTripReminder.isChecked();

        if (reminderEnabled
                && eventAt <= System.currentTimeMillis()) {

            Toast.makeText(
                    this,
                    R.string.trip_reminder_time_must_be_future,
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        long now = System.currentTimeMillis();

        TripPlanner_DB.TripPlan trip =
                new TripPlanner_DB.TripPlan();

        trip.id = editingTripId;
        trip.title = title;

        trip.eventDate = new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(selectedDateTime.getTime());

        trip.eventTime = new SimpleDateFormat(
                "HH:mm",
                Locale.US
        ).format(selectedDateTime.getTime());

        trip.eventAt = eventAt;
        trip.peopleCount = peopleCount;
        trip.details = details;
        trip.information = information;
        trip.reminderEnabled = reminderEnabled;
        trip.completedAt = 0L;

        trip.createdAt =
                editingCreatedAt > 0L
                        ? editingCreatedAt
                        : now;

        trip.updatedAt = now;

        long savedId;

        try {

            savedId = database.saveTrip(
                    trip,
                    draftItems
            );

        } catch (Exception exception) {

            Toast.makeText(
                    this,
                    getString(
                            R.string.trip_save_failed,
                            exception.getMessage() == null
                                    ? ""
                                    : exception.getMessage()
                    ),
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        if (savedId <= 0L) {

            Toast.makeText(
                    this,
                    R.string.trip_save_failed_simple,
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        if (reminderEnabled) {

            TripReminderScheduler.schedule(
                    this,
                    savedId,
                    title,
                    eventAt
            );

            requestNotificationPermissionIfNeeded();

        } else {

            TripReminderScheduler.cancel(this, savedId);
        }

        clearForm();
        loadTripRecords();

        Toast.makeText(
                this,
                R.string.trip_saved_success,
                Toast.LENGTH_SHORT
        ).show();

        if (reminderEnabled
                && !TripReminderScheduler.canScheduleExactAlarms(this)) {

            showExactAlarmPermissionDialog();
        }
    }

    private void requestNotificationPermissionIfNeeded() {

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED) {

            requestPermissions(
                    new String[]{
                            Manifest.permission.POST_NOTIFICATIONS
                    },
                    5201
            );
        }
    }

    private void showExactAlarmPermissionDialog() {

        new AlertDialog.Builder(this)
                .setTitle(R.string.trip_exact_alarm_title)
                .setMessage(R.string.trip_exact_alarm_message)
                .setNegativeButton(
                        R.string.trip_not_now,
                        null
                )
                .setPositiveButton(
                        R.string.trip_open_settings,
                        (dialog, which) -> {

                            try {

                                Intent intent = new Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:" + getPackageName())
                                );

                                startActivity(intent);

                            } catch (Exception exception) {

                                Toast.makeText(
                                        this,
                                        R.string.trip_exact_alarm_settings_failed,
                                        Toast.LENGTH_LONG
                                ).show();
                            }
                        }
                )
                .show();
    }

    private void clearForm() {

        editingTripId = -1L;
        editingCreatedAt = 0L;

        etTripTitle.setText("");
        etTripPeople.setText("");
        etTripDetails.setText("");
        etTripInformation.setText("");
        etTripBringItem.setText("");

        draftItems.clear();

        renderDraftItems();

        switchTripReminder.setChecked(false);

        initializeDateTime();

        btnSaveTrip.setText(
                R.string.trip_save_button
        );

        btnClearTrip.setText(
                R.string.trip_clear_button
        );
    }

    private void editTrip(TripPlanner_DB.TripPlan trip) {

        if (trip.completedAt > 0L) {

            Toast.makeText(
                    this,
                    R.string.trip_status_completed,
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        editingTripId = trip.id;
        editingCreatedAt = trip.createdAt;

        etTripTitle.setText(trip.title);

        etTripPeople.setText(
                String.valueOf(trip.peopleCount)
        );

        etTripDetails.setText(trip.details);

        etTripInformation.setText(
                trip.information == null
                        ? ""
                        : trip.information
        );

        switchTripReminder.setChecked(
                trip.reminderEnabled
        );

        selectedDateTime = Calendar.getInstance();

        selectedDateTime.setTimeInMillis(
                trip.eventAt
        );

        updateDateTimeLabels();

        draftItems.clear();

        List<TripPlanner_DB.TripItem> savedItems =
                database.getTripItems(trip.id);

        if (savedItems != null) {

            for (TripPlanner_DB.TripItem item : savedItems) {

                draftItems.add(
                        new TripPlanner_DB.TripItem(
                                item.name,
                                item.checked
                        )
                );
            }
        }

        renderDraftItems();

        btnSaveTrip.setText(
                R.string.trip_update_button
        );

        tripPlannerScroll.smoothScrollTo(0, 0);
    }

    private void loadTripRecords() {

        if (database == null
                || isFinishing()
                || isDestroyed()) {
            return;
        }

        List<TripPlanner_DB.TripPlan> trips =
                database.getVisibleTrips();

        tripRecordsContainer.removeAllViews();

        txtNoTripRecords.setVisibility(
                trips.isEmpty()
                        ? View.VISIBLE
                        : View.GONE
        );

        for (TripPlanner_DB.TripPlan trip : trips) {
            addTripRecordCard(trip);
        }
    }

    private void addTripRecordCard(
            TripPlanner_DB.TripPlan trip
    ) {

        MaterialCardView card = new MaterialCardView(this);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(12);

        card.setLayoutParams(cardParams);
        card.setRadius(dp(16));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(0xFFFFFFFF);
        card.setStrokeColor(0xFFDDE9DF);
        card.setStrokeWidth(dp(1));

        LinearLayout content = new LinearLayout(this);

        content.setOrientation(LinearLayout.VERTICAL);

        content.setPadding(
                dp(15),
                dp(14),
                dp(15),
                dp(14)
        );

        TextView title = createTextView(
                trip.title,
                17,
                0xFF183D2B
        );

        title.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        TextView dateTimePeople = createTextView(
                getString(
                        R.string.trip_record_date_time_people,
                        formatDate(trip.eventAt),
                        formatTime(trip.eventAt),
                        trip.peopleCount
                ),
                12,
                0xFF526257
        );

        setTopMargin(dateTimePeople, 6);

        TextView status = createTextView(
                getString(
                        R.string.trip_record_status,
                        getTripStatus(trip)
                ),
                12,
                trip.completedAt > 0L
                        ? 0xFF65736A
                        : 0xFF285C3D
        );

        status.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        setTopMargin(status, 7);

        TextView details = createTextView(
                getString(
                        R.string.trip_record_details,
                        trip.details
                ),
                13,
                0xFF526257
        );

        setTopMargin(details, 8);

        content.addView(title);
        content.addView(dateTimePeople);
        content.addView(status);
        content.addView(details);

        if (trip.information != null
                && !trip.information.trim().isEmpty()) {

            TextView information = createTextView(
                    getString(
                            R.string.trip_record_information,
                            trip.information
                    ),
                    12,
                    0xFF65736A
            );

            setTopMargin(information, 6);

            content.addView(information);
        }

        TextView thingsTitle = createTextView(
                R.string.trip_record_things_title,
                13,
                0xFF244D35
        );

        thingsTitle.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        setTopMargin(thingsTitle, 11);

        content.addView(thingsTitle);

        List<TripPlanner_DB.TripItem> tripItems =
                database.getTripItems(trip.id);

        if (tripItems == null || tripItems.isEmpty()) {

            TextView noItems = createTextView(
                    R.string.trip_record_no_items,
                    12,
                    0xFF65736A
            );

            content.addView(noItems);

        } else {

            for (TripPlanner_DB.TripItem item : tripItems) {

                CheckBox itemCheck = new CheckBox(this);

                itemCheck.setText(item.name);
                itemCheck.setTextColor(0xFF526257);
                itemCheck.setTextSize(12);
                itemCheck.setChecked(item.checked);
                itemCheck.setEnabled(trip.completedAt == 0L);

                content.addView(itemCheck);

                itemCheck.setOnCheckedChangeListener(
                        (buttonView, checked) ->
                                database.setItemChecked(item.id, checked)
                );
            }
        }

        LinearLayout reminderRow = new LinearLayout(this);

        reminderRow.setOrientation(LinearLayout.HORIZONTAL);
        reminderRow.setGravity(Gravity.CENTER_VERTICAL);

        setTopMargin(reminderRow, 8);

        TextView reminderLabel = createTextView(
                R.string.trip_record_reminder_label,
                12,
                0xFF244D35
        );

        LinearLayout.LayoutParams reminderLabelParams =
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                );

        reminderRow.addView(
                reminderLabel,
                reminderLabelParams
        );

        TextView reminderState = createTextView(
                trip.reminderEnabled
                        ? R.string.trip_record_reminder_on
                        : R.string.trip_record_reminder_off,
                11,
                0xFF526257
        );

        reminderRow.addView(reminderState);

        SwitchCompat reminderSwitch = new SwitchCompat(this);

        reminderSwitch.setChecked(trip.reminderEnabled);
        reminderSwitch.setEnabled(trip.completedAt == 0L);
        reminderSwitch.setPadding(dp(6), 0, 0, 0);

        reminderRow.addView(reminderSwitch);

        reminderSwitch.setOnCheckedChangeListener(
                (buttonView, checked) -> {

                    if (checked
                            && trip.eventAt <= System.currentTimeMillis()) {

                        reminderSwitch.setChecked(false);

                        Toast.makeText(
                                this,
                                R.string.trip_reminder_time_must_be_future,
                                Toast.LENGTH_LONG
                        ).show();

                        return;
                    }

                    database.setReminderEnabled(
                            trip.id,
                            checked
                    );

                    if (checked) {

                        TripReminderScheduler.schedule(
                                this,
                                trip.id,
                                trip.title,
                                trip.eventAt
                        );

                        requestNotificationPermissionIfNeeded();

                        if (!TripReminderScheduler.canScheduleExactAlarms(this)) {
                            showExactAlarmPermissionDialog();
                        }

                    } else {

                        TripReminderScheduler.cancel(
                                this,
                                trip.id
                        );

                        TripAlarmService.stopIfTrip(
                                this,
                                trip.id
                        );
                    }

                    loadTripRecords();
                }
        );

        content.addView(reminderRow);

        if (trip.completedAt > 0L) {

            TextView completedNote = createTextView(
                    R.string.trip_completed_remove_note,
                    11,
                    0xFF8A514B
            );

            setTopMargin(completedNote, 8);

            content.addView(completedNote);
        }

        LinearLayout actions = new LinearLayout(this);

        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        setTopMargin(actions, 12);

        MaterialButton editButton = createActionButton(
                R.string.trip_edit_button,
                0xFF285C3D
        );

        MaterialButton stopButton = createActionButton(
                R.string.trip_stop_ringing_button,
                0xFFAE302A
        );

        MaterialButton completeButton = createActionButton(
                R.string.trip_complete_button,
                0xFF54715D
        );

        stopButton.setVisibility(
                TripAlarmService.isRingingFor(trip.id)
                        ? View.VISIBLE
                        : View.GONE
        );

        completeButton.setVisibility(
                trip.completedAt > 0L
                        ? View.GONE
                        : View.VISIBLE
        );

        editButton.setEnabled(trip.completedAt == 0L);

        addAction(actions, stopButton);
        addAction(actions, editButton);
        addAction(actions, completeButton);

        editButton.setOnClickListener(
                view -> editTrip(trip)
        );

        stopButton.setOnClickListener(view -> {

            TripAlarmService.stopIfTrip(
                    this,
                    trip.id
            );

            Toast.makeText(
                    this,
                    R.string.trip_alarm_stopped,
                    Toast.LENGTH_SHORT
            ).show();

            loadTripRecords();
        });

        completeButton.setOnClickListener(
                view -> confirmCompleteTrip(trip)
        );

        content.addView(actions);

        card.addView(content);

        tripRecordsContainer.addView(card);
    }

    private void confirmCompleteTrip(
            TripPlanner_DB.TripPlan trip
    ) {

        new AlertDialog.Builder(this)
                .setTitle(R.string.trip_complete_confirm_title)
                .setMessage(
                        getString(
                                R.string.trip_complete_confirm_message,
                                trip.title
                        )
                )
                .setNegativeButton(
                        R.string.trip_cancel,
                        null
                )
                .setPositiveButton(
                        R.string.trip_complete_button,
                        (dialog, which) -> completeTrip(trip)
                )
                .show();
    }

    private void completeTrip(
            TripPlanner_DB.TripPlan trip
    ) {

        TripReminderScheduler.cancel(
                this,
                trip.id
        );

        TripAlarmService.stopIfTrip(
                this,
                trip.id
        );

        if (database.markCompleted(trip.id)) {

            TripPlanner_DB.TripPlan completedTrip =
                    database.getTrip(trip.id);

            if (completedTrip != null) {

                TripReminderScheduler.scheduleCompletedCleanup(
                        this,
                        trip.id,
                        completedTrip.completedAt + 300000L
                );
            }

            loadTripRecords();

            Toast.makeText(
                    this,
                    R.string.trip_completed_success,
                    Toast.LENGTH_SHORT
            ).show();

            mainHandler.removeCallbacks(cleanupRunnable);

            mainHandler.postDelayed(
                    cleanupRunnable,
                    300000L
            );
        }
    }

    private String getTripStatus(
            TripPlanner_DB.TripPlan trip
    ) {

        if (trip.completedAt > 0L) {
            return getString(R.string.trip_status_completed);
        }

        if (trip.eventAt <= System.currentTimeMillis()) {
            return getString(R.string.trip_status_in_progress);
        }

        return getString(R.string.trip_status_upcoming);
    }

    private String formatDate(long time) {

        return new SimpleDateFormat(
                "EEE, MMM dd, yyyy",
                Locale.getDefault()
        ).format(new Date(time));
    }

    private String formatTime(long time) {

        return new SimpleDateFormat(
                "hh:mm a",
                Locale.getDefault()
        ).format(new Date(time));
    }

    private TextView createTextView(
            int stringResource,
            int textSize,
            int textColor
    ) {

        return createTextView(
                getString(stringResource),
                textSize,
                textColor
        );
    }

    private TextView createTextView(
            String text,
            int textSize,
            int textColor
    ) {

        TextView textView = new TextView(this);

        textView.setText(text);
        textView.setTextColor(textColor);
        textView.setTextSize(textSize);
        textView.setLineSpacing(dp(2), 1f);

        return textView;
    }

    private MaterialButton createActionButton(
            int textResource,
            int backgroundColor
    ) {

        MaterialButton button = new MaterialButton(this);

        button.setText(textResource);
        button.setAllCaps(false);
        button.setTextSize(10);
        button.setMinHeight(dp(35));
        button.setMinimumHeight(dp(35));
        button.setMinWidth(0);
        button.setPadding(dp(7), 0, dp(7), 0);
        button.setCornerRadius(dp(9));

        button.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                        backgroundColor
                )
        );

        button.setTextColor(0xFFFFFFFF);

        return button;
    }

    private void addAction(
            LinearLayout row,
            MaterialButton button
    ) {

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        0,
                        dp(36),
                        1f
                );

        params.setMarginStart(dp(3));
        params.setMarginEnd(dp(3));

        row.addView(button, params);
    }

    private void setTopMargin(
            View view,
            int marginDp
    ) {

        ViewGroup.LayoutParams existingParams =
                view.getLayoutParams();

        int width = existingParams == null
                ? LinearLayout.LayoutParams.MATCH_PARENT
                : existingParams.width;

        int height = existingParams == null
                ? LinearLayout.LayoutParams.WRAP_CONTENT
                : existingParams.height;

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(width, height);

        params.topMargin = dp(marginDp);

        view.setLayoutParams(params);
    }

    private int dp(float value) {

        return Math.round(
                value * getResources()
                        .getDisplayMetrics()
                        .density
        );
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (!AccountSessionManager.enforceAccess(this)) {
            finish();
            return;
        }

        database.deleteExpiredCompletedTrips();

        TripReminderScheduler.scheduleAll(this);

        loadTripRecords();
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults
    ) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode == 5201
                && (grantResults.length == 0
                || grantResults[0] != PackageManager.PERMISSION_GRANTED)) {

            Toast.makeText(
                    this,
                    R.string.trip_notification_permission_note,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    protected void onDestroy() {

        mainHandler.removeCallbacks(cleanupRunnable);

        super.onDestroy();
    }
}
