
package com.example.lakbay;

import android.content.res.ColorStateList;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class TrustedFriendsActivity extends AppCompatActivity {

    private EditText inputFriendName;
    private EditText inputFriendPhone;
    private EditText inputFriendEmail;
    private EditText inputFriendRelationship;

    private TextView txtTrustedFriendsCount;
    private TextView txtTrustedFriendsFormTitle;
    private TextView txtNoTrustedFriends;

    private MaterialButton btnSaveFriend;
    private MaterialButton btnCancelFriendEdit;
    private MaterialButton btnPrepareFriendsSOS;

    private LinearLayout trustedFriendsContainer;

    private long editingFriendId = -1L;

    private final ArrayList<TrustedFriend> trustedFriends =
            new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!AccountSessionManager.enforceAccess(this)) {
            return;
        }

        setContentView(R.layout.activity_trusted_friends);

        initializeViews();
        setupListeners();
        loadTrustedFriends();
    }

    private void initializeViews() {

        inputFriendName = findViewById(R.id.inputFriendName);
        inputFriendPhone = findViewById(R.id.inputFriendPhone);
        inputFriendEmail = findViewById(R.id.inputFriendEmail);
        inputFriendRelationship = findViewById(R.id.inputFriendRelationship);

        txtTrustedFriendsCount =
                findViewById(R.id.txtTrustedFriendsCount);

        txtTrustedFriendsFormTitle =
                findViewById(R.id.txtTrustedFriendsFormTitle);

        txtNoTrustedFriends =
                findViewById(R.id.txtNoTrustedFriends);

        btnSaveFriend = findViewById(R.id.btnSaveFriend);
        btnCancelFriendEdit = findViewById(R.id.btnCancelFriendEdit);
        btnPrepareFriendsSOS = findViewById(R.id.btnPrepareFriendsSOS);

        trustedFriendsContainer =
                findViewById(R.id.trustedFriendsContainer);
    }

    private void setupListeners() {

        findViewById(R.id.btnTrustedFriendsBack)
                .setOnClickListener(view -> finish());

        btnSaveFriend.setOnClickListener(
                view -> saveTrustedFriend()
        );

        btnCancelFriendEdit.setOnClickListener(
                view -> resetForm()
        );

        btnPrepareFriendsSOS.setOnClickListener(
                view -> prepareFriendsSOS()
        );
    }

    private void saveTrustedFriend() {

        String name = inputFriendName.getText()
                .toString()
                .trim();

        String phone = inputFriendPhone.getText()
                .toString()
                .trim();

        String email = inputFriendEmail.getText()
                .toString()
                .trim();

        String relationship = inputFriendRelationship.getText()
                .toString()
                .trim();

        if (name.isEmpty()) {

            inputFriendName.setError(
                    getString(R.string.trusted_friends_name_required)
            );

            inputFriendName.requestFocus();

            return;
        }

        String normalizedPhone = normalizePhone(phone);

        if (normalizedPhone.length() < 7
                || normalizedPhone.length() > 15) {

            inputFriendPhone.setError(
                    getString(R.string.trusted_friends_phone_required)
            );

            inputFriendPhone.requestFocus();

            return;
        }

        if (!email.isEmpty()
                && !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {

            inputFriendEmail.setError(
                    getString(R.string.trusted_friends_email_invalid)
            );

            inputFriendEmail.requestFocus();

            return;
        }

        if (isDuplicatePhone(
                normalizedPhone,
                editingFriendId
        )) {

            Toast.makeText(
                    this,
                    R.string.trusted_friends_duplicate_phone,
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        lakbayemergecy_DB helper =
                new lakbayemergecy_DB(this);

        SQLiteDatabase database = null;

        try {

            database = helper.getWritableDatabase();

            ContentValues values = new ContentValues();

            values.put("name", name);
            values.put("phone_number", phone);
            values.put("email", email);
            values.put("relationship", relationship);

            if (editingFriendId == -1L) {

                values.put(
                        "created_at",
                        new SimpleDateFormat(
                                "yyyy-MM-dd HH:mm:ss",
                                Locale.US
                        ).format(new Date())
                );

                long result = database.insertOrThrow(
                        "trusted_friends",
                        null,
                        values
                );

                if (result != -1L) {

                    Toast.makeText(
                            this,
                            R.string.trusted_friends_saved_success,
                            Toast.LENGTH_SHORT
                    ).show();

                    resetForm();
                    loadTrustedFriends();
                }

            } else {

                int result = database.update(
                        "trusted_friends",
                        values,
                        "id = ?",
                        new String[]{
                                String.valueOf(editingFriendId)
                        }
                );

                if (result > 0) {

                    Toast.makeText(
                            this,
                            R.string.trusted_friends_updated_success,
                            Toast.LENGTH_SHORT
                    ).show();

                    resetForm();
                    loadTrustedFriends();

                } else {

                    Toast.makeText(
                            this,
                            R.string.trusted_friends_save_failed,
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

        } catch (Exception exception) {

            Toast.makeText(
                    this,
                    R.string.trusted_friends_save_failed,
                    Toast.LENGTH_LONG
            ).show();

        } finally {

            if (database != null && database.isOpen()) {
                database.close();
            }

            helper.close();
        }
    }

    private boolean isDuplicatePhone(
            String normalizedPhone,
            long excludedId
    ) {

        lakbayemergecy_DB helper =
                new lakbayemergecy_DB(this);

        SQLiteDatabase database = null;
        Cursor cursor = null;

        try {

            database = helper.getReadableDatabase();

            cursor = database.query(
                    "trusted_friends",
                    new String[]{
                            "id",
                            "phone_number"
                    },
                    null,
                    null,
                    null,
                    null,
                    null
            );

            while (cursor.moveToNext()) {

                long id = cursor.getLong(0);

                if (id == excludedId) {
                    continue;
                }

                String savedPhone = cursor.getString(1);

                if (normalizePhone(savedPhone)
                        .equals(normalizedPhone)) {

                    return true;
                }
            }

        } catch (Exception exception) {

            return false;

        } finally {

            if (cursor != null) {
                cursor.close();
            }

            if (database != null && database.isOpen()) {
                database.close();
            }

            helper.close();
        }

        return false;
    }

    private String normalizePhone(String phone) {

        if (phone == null) {
            return "";
        }

        return phone.replaceAll("[^0-9]", "");
    }

    private void loadTrustedFriends() {

        trustedFriends.clear();

        lakbayemergecy_DB helper =
                new lakbayemergecy_DB(this);

        SQLiteDatabase database = null;
        Cursor cursor = null;

        try {

            database = helper.getReadableDatabase();

            cursor = database.query(
                    "trusted_friends",
                    new String[]{
                            "id",
                            "name",
                            "phone_number",
                            "email",
                            "relationship"
                    },
                    null,
                    null,
                    null,
                    null,
                    "name COLLATE NOCASE ASC"
            );

            while (cursor.moveToNext()) {

                TrustedFriend friend = new TrustedFriend();

                friend.id = cursor.getLong(0);
                friend.name = cursor.getString(1);
                friend.phone = cursor.getString(2);
                friend.email = cursor.getString(3);
                friend.relationship = cursor.getString(4);

                trustedFriends.add(friend);
            }

        } catch (Exception exception) {

            Toast.makeText(
                    this,
                    R.string.trusted_friends_save_failed,
                    Toast.LENGTH_LONG
            ).show();

        } finally {

            if (cursor != null) {
                cursor.close();
            }

            if (database != null && database.isOpen()) {
                database.close();
            }

            helper.close();
        }

        displayTrustedFriends();
    }

    private void displayTrustedFriends() {

        trustedFriendsContainer.removeAllViews();

        int count = trustedFriends.size();

        if (count == 0) {

            txtTrustedFriendsCount.setText(
                    R.string.trusted_friends_count_empty
            );

            txtNoTrustedFriends.setVisibility(View.VISIBLE);

        } else {

            txtTrustedFriendsCount.setText(
                    getString(
                            R.string.trusted_friends_count,
                            count
                    )
            );

            txtNoTrustedFriends.setVisibility(View.GONE);
        }

        for (TrustedFriend friend : trustedFriends) {
            addTrustedFriendCard(friend);
        }
    }

    private void addTrustedFriendCard(TrustedFriend friend) {

        MaterialCardView card = new MaterialCardView(this);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(10);

        card.setLayoutParams(cardParams);
        card.setRadius(dp(17));
        card.setCardElevation(dp(3));
        card.setCardBackgroundColor(0xFFFFFFFF);
        card.setStrokeColor(0xFFDDE9DF);
        card.setStrokeWidth(dp(1));

        LinearLayout content = new LinearLayout(this);

        content.setOrientation(LinearLayout.VERTICAL);

        content.setPadding(
                dp(16),
                dp(15),
                dp(16),
                dp(13)
        );

        TextView name = new TextView(this);

        name.setText(friend.name);
        name.setTextColor(0xFF183D2B);
        name.setTextSize(17);
        name.setTypeface(null, android.graphics.Typeface.BOLD);

        TextView phone = createDetailText(
                getString(
                        R.string.trusted_friends_phone_label,
                        friend.phone
                )
        );

        content.addView(name);
        content.addView(phone);

        if (friend.email != null && !friend.email.trim().isEmpty()) {

            content.addView(
                    createDetailText(
                            getString(
                                    R.string.trusted_friends_email_label,
                                    friend.email
                            )
                    )
            );
        }

        if (friend.relationship != null
                && !friend.relationship.trim().isEmpty()) {

            content.addView(
                    createDetailText(
                            getString(
                                    R.string.trusted_friends_relationship_label,
                                    friend.relationship
                            )
                    )
            );
        }

        LinearLayout actions = new LinearLayout(this);

        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        MaterialButton editButton = createActionButton(
                R.string.trusted_friends_edit,
                0xFF285C3D
        );

        MaterialButton deleteButton = createActionButton(
                R.string.trusted_friends_delete,
                0xFFAE302A
        );

        LinearLayout.LayoutParams editParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        dp(38)
                );

        editParams.setMarginStart(dp(5));

        actions.addView(
                editButton,
                editParams
        );

        LinearLayout.LayoutParams deleteParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        dp(38)
                );

        deleteParams.setMarginStart(dp(7));

        actions.addView(
                deleteButton,
                deleteParams
        );

        editButton.setOnClickListener(
                view -> populateEditForm(friend)
        );

        deleteButton.setOnClickListener(
                view -> confirmDeleteFriend(friend)
        );

        LinearLayout.LayoutParams actionParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        actionParams.topMargin = dp(9);

        content.addView(
                actions,
                actionParams
        );

        card.addView(content);

        trustedFriendsContainer.addView(card);
    }

    private TextView createDetailText(String value) {

        TextView textView = new TextView(this);

        textView.setText(value);
        textView.setTextColor(0xFF526257);
        textView.setTextSize(13);
        textView.setPadding(0, dp(5), 0, 0);

        return textView;
    }

    private MaterialButton createActionButton(
            int textResource,
            int backgroundColor
    ) {

        MaterialButton button = new MaterialButton(this);

        button.setText(textResource);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setMinHeight(dp(38));
        button.setMinimumHeight(dp(38));
        button.setPadding(dp(12), 0, dp(12), 0);
        button.setCornerRadius(dp(10));

        button.setBackgroundTintList(
                ColorStateList.valueOf(backgroundColor)
        );

        button.setTextColor(0xFFFFFFFF);

        return button;
    }

    private void populateEditForm(TrustedFriend friend) {

        editingFriendId = friend.id;

        inputFriendName.setText(friend.name);
        inputFriendPhone.setText(friend.phone);
        inputFriendEmail.setText(friend.email);
        inputFriendRelationship.setText(friend.relationship);

        txtTrustedFriendsFormTitle.setText(
                R.string.trusted_friends_edit_title
        );

        btnSaveFriend.setText(
                R.string.trusted_friends_update
        );

        btnCancelFriendEdit.setVisibility(View.VISIBLE);

        inputFriendName.requestFocus();
    }

    private void resetForm() {

        editingFriendId = -1L;

        inputFriendName.setText("");
        inputFriendPhone.setText("");
        inputFriendEmail.setText("");
        inputFriendRelationship.setText("");

        inputFriendName.setError(null);
        inputFriendPhone.setError(null);
        inputFriendEmail.setError(null);

        txtTrustedFriendsFormTitle.setText(
                R.string.trusted_friends_add_title
        );

        btnSaveFriend.setText(
                R.string.trusted_friends_save
        );

        btnCancelFriendEdit.setVisibility(View.GONE);
    }

    private void confirmDeleteFriend(TrustedFriend friend) {

        new AlertDialog.Builder(this)
                .setTitle(R.string.trusted_friends_delete_title)
                .setMessage(
                        getString(
                                R.string.trusted_friends_delete_message,
                                friend.name
                        )
                )
                .setNegativeButton(
                        R.string.trusted_friends_cancel,
                        null
                )
                .setPositiveButton(
                        R.string.trusted_friends_delete,
                        (dialog, which) ->
                                deleteTrustedFriend(friend.id)
                )
                .show();
    }

    private void deleteTrustedFriend(long friendId) {

        lakbayemergecy_DB helper =
                new lakbayemergecy_DB(this);

        SQLiteDatabase database = null;

        try {

            database = helper.getWritableDatabase();

            int deleted = database.delete(
                    "trusted_friends",
                    "id = ?",
                    new String[]{
                            String.valueOf(friendId)
                    }
            );

            if (deleted > 0) {

                if (editingFriendId == friendId) {
                    resetForm();
                }

                Toast.makeText(
                        this,
                        R.string.trusted_friends_deleted_success,
                        Toast.LENGTH_SHORT
                ).show();

                loadTrustedFriends();

            } else {

                Toast.makeText(
                        this,
                        R.string.trusted_friends_delete_failed,
                        Toast.LENGTH_LONG
                ).show();
            }

        } catch (Exception exception) {

            Toast.makeText(
                    this,
                    R.string.trusted_friends_delete_failed,
                    Toast.LENGTH_LONG
            ).show();

        } finally {

            if (database != null && database.isOpen()) {
                database.close();
            }

            helper.close();
        }
    }

    private void prepareFriendsSOS() {

        lakbayemergecy_DB helper =
                new lakbayemergecy_DB(this);

        SQLiteDatabase database = null;
        Cursor friendsCursor = null;
        Cursor locationCursor = null;

        ArrayList<String> phoneNumbers = new ArrayList<>();

        String latitude;
        String longitude;
        String accuracy;
        long capturedAt;

        try {

            database = helper.getReadableDatabase();

            friendsCursor = database.query(
                    "trusted_friends",
                    new String[]{"phone_number"},
                    null,
                    null,
                    null,
                    null,
                    "name COLLATE NOCASE ASC"
            );

            while (friendsCursor.moveToNext()) {

                String phone = friendsCursor.getString(0);

                if (phone != null && !phone.trim().isEmpty()) {
                    phoneNumbers.add(phone.trim());
                }
            }

            if (phoneNumbers.isEmpty()) {

                Toast.makeText(
                        this,
                        R.string.trusted_friends_sos_no_contacts,
                        Toast.LENGTH_LONG
                ).show();

                return;
            }

            locationCursor = database.query(
                    "saved_locations",
                    new String[]{
                            "latitude",
                            "longitude",
                            "accuracy_m",
                            "captured_at"
                    },
                    null,
                    null,
                    null,
                    null,
                    "captured_at DESC",
                    "1"
            );

            if (!locationCursor.moveToFirst()) {

                Toast.makeText(
                        this,
                        R.string.trusted_friends_sos_no_location,
                        Toast.LENGTH_LONG
                ).show();

                return;
            }

            latitude = String.format(
                    Locale.US,
                    "%.6f",
                    locationCursor.getDouble(0)
            );

            longitude = String.format(
                    Locale.US,
                    "%.6f",
                    locationCursor.getDouble(1)
            );

            float accuracyValue = locationCursor.getFloat(2);

            if (accuracyValue >= 0) {

                accuracy = String.format(
                        Locale.getDefault(),
                        getString(R.string.emergency_gps_accuracy_value),
                        accuracyValue
                );

            } else {

                accuracy = getString(
                        R.string.emergency_gps_unavailable
                );
            }

            capturedAt = locationCursor.getLong(3);

        } catch (Exception exception) {

            Toast.makeText(
                    this,
                    R.string.trusted_friends_sos_no_location,
                    Toast.LENGTH_LONG
            ).show();

            return;

        } finally {

            if (friendsCursor != null) {
                friendsCursor.close();
            }

            if (locationCursor != null) {
                locationCursor.close();
            }

            if (database != null && database.isOpen()) {
                database.close();
            }

            helper.close();
        }

        String timestamp = formatTimestamp(capturedAt);

        String mapUrl = String.format(
                Locale.US,
                "https://maps.google.com/?q=%s,%s",
                latitude,
                longitude
        );

        String message = getString(
                R.string.trusted_friends_sos_message,
                latitude,
                longitude,
                accuracy,
                timestamp,
                mapUrl
        );

        String recipients = TextUtils.join(";", phoneNumbers);

        try {

            Intent intent = new Intent(
                    Intent.ACTION_SENDTO,
                    Uri.parse("smsto:" + recipients)
            );

            intent.putExtra(
                    "sms_body",
                    message
            );

            if (intent.resolveActivity(getPackageManager()) != null) {

                startActivity(intent);

            } else {

                Toast.makeText(
                        this,
                        R.string.trusted_friends_sos_no_sms_app,
                        Toast.LENGTH_LONG
                ).show();
            }

        } catch (Exception exception) {

            Toast.makeText(
                    this,
                    R.string.trusted_friends_sos_failed,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private String formatTimestamp(long timestamp) {

        if (timestamp <= 0L) {

            return getString(
                    R.string.emergency_gps_unavailable
            );
        }

        SimpleDateFormat format = new SimpleDateFormat(
                "MMM dd, yyyy hh:mm a",
                Locale.getDefault()
        );

        return format.format(new Date(timestamp));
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

        AccountSessionManager.enforceAccess(this);

        loadTrustedFriends();
    }

    private static class TrustedFriend {

        long id;
        String name;
        String phone;
        String email;
        String relationship;
    }
}
