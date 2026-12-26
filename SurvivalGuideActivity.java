package com.example.lakbay;

import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class SurvivalGuideActivity extends AppCompatActivity {

    private static final String TAG = "SurvivalGuideActivity";
    private static final String DATABASE_NAME = "knowledge_Sqlite.db";
    private static final String TABLE_NAME = "tb_survivalref";

    public static final String EXTRA_NAME = "guide_name";
    public static final String EXTRA_CATEGORY = "guide_category";
    public static final String EXTRA_DETAILS = "guide_details";
    public static final String EXTRA_INFORMATION = "guide_information";
    public static final String EXTRA_STATUS = "guide_status";
    public static final String EXTRA_TAGALOG = "guide_tagalog";
    public static final String EXTRA_ENGLISH = "guide_english";

    private EditText etSearchGuide;
    private LinearLayout layoutSurvivalGuideList;
    private LinearLayout layoutEmptyState;
    private ScrollView scrollSurvivalGuides;

    private final List<SurvivalGuide> survivalGuides = new ArrayList<>();

    private String databaseError = "";

    private static class SurvivalGuide {

        String name;
        String category;
        String details;
        String information;
        String status;
        String tagalogVersion;
        String englishVersion;

        SurvivalGuide(
                String name,
                String category,
                String details,
                String information,
                String status,
                String tagalogVersion,
                String englishVersion
        ) {
            this.name = name;
            this.category = category;
            this.details = details;
            this.information = information;
            this.status = status;
            this.tagalogVersion = tagalogVersion;
            this.englishVersion = englishVersion;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_survival_guide);

        initializeViews();
        setupNavigation();
        setupSearch();

        loadGuidesFromDatabase();
        displayGuides("");

        if (!databaseError.isEmpty()) {
            Toast.makeText(
                    this,
                    databaseError,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void initializeViews() {
        etSearchGuide = findViewById(R.id.etSearchGuide);
        layoutSurvivalGuideList = findViewById(R.id.layoutSurvivalGuideList);
        layoutEmptyState = findViewById(R.id.layoutEmptyState);
        scrollSurvivalGuides = findViewById(R.id.scrollSurvivalGuides);
    }

    private void setupNavigation() {
        MaterialButton btnBack = findViewById(R.id.btnBack);

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
    }

    private void setupSearch() {
        etSearchGuide.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s,
                    int start,
                    int count,
                    int after
            ) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s,
                    int start,
                    int before,
                    int count
            ) {
                displayGuides(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void loadGuidesFromDatabase() {
        survivalGuides.clear();
        databaseError = "";

        try {
            File databaseFile = prepareDatabaseFile();

            if (!databaseFile.isFile()) {
                throw new IOException(
                        getString(R.string.survival_guide_database_not_found)
                );
            }

            try (SQLiteDatabase database = SQLiteDatabase.openDatabase(
                    databaseFile.getAbsolutePath(),
                    null,
                    SQLiteDatabase.OPEN_READONLY
            )) {

                Set<String> columns = getTableColumns(database);

                if (columns.isEmpty()) {
                    throw new IllegalStateException(
                            "Table " + TABLE_NAME + " was not found or has no columns."
                    );
                }

                if (!columns.contains("name")) {
                    throw new IllegalStateException(
                            "The Name column is missing in " + TABLE_NAME + "."
                    );
                }

                String query =
                        "SELECT " +
                                "\"Name\" AS guide_name, " +
                                getOptionalColumn(columns, "category") + ", " +
                                getOptionalColumn(columns, "details") + ", " +
                                getOptionalColumn(columns, "information") + ", " +
                                getOptionalColumn(columns, "status") + ", " +
                                getOptionalColumn(columns, "tagalog_version") + ", " +
                                getOptionalColumn(columns, "english_version") +
                                " FROM \"" + TABLE_NAME + "\"" +
                                " ORDER BY \"Name\" COLLATE NOCASE ASC";

                try (Cursor cursor = database.rawQuery(query, null)) {

                    while (cursor.moveToNext()) {

                        String name = getColumnValue(cursor, "guide_name");
                        String category = getColumnValue(cursor, "category");
                        String details = getColumnValue(cursor, "details");
                        String information = getColumnValue(cursor, "information");
                        String status = getColumnValue(cursor, "status");
                        String tagalogVersion = getColumnValue(cursor, "tagalog_version");
                        String englishVersion = getColumnValue(cursor, "english_version");

                        if (!name.isEmpty()) {
                            survivalGuides.add(new SurvivalGuide(
                                    name,
                                    category,
                                    details,
                                    information,
                                    status,
                                    tagalogVersion,
                                    englishVersion
                            ));
                        }
                    }
                }
            }

            Log.d(TAG, "Total survival guides: " + survivalGuides.size());

        } catch (Exception e) {
            databaseError = getString(R.string.survival_guide_database_error)
                    + " " + e.getMessage();

            Log.e(TAG, "Failed to load survival guides.", e);
        }
    }

    private Set<String> getTableColumns(SQLiteDatabase database) {
        Set<String> columns = new HashSet<>();

        try (Cursor cursor = database.rawQuery(
                "PRAGMA table_info(\"" + TABLE_NAME + "\")",
                null
        )) {

            int nameIndex = cursor.getColumnIndex("name");

            while (cursor.moveToNext()) {
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    columns.add(
                            cursor.getString(nameIndex).toLowerCase(Locale.ROOT)
                    );
                }
            }
        }

        return columns;
    }

    private String getOptionalColumn(
            Set<String> columns,
            String columnName
    ) {
        if (columns.contains(columnName.toLowerCase(Locale.ROOT))) {
            return "\"" + columnName + "\" AS \"" + columnName + "\"";
        }

        return "'' AS \"" + columnName + "\"";
    }

    private File prepareDatabaseFile() throws IOException {
        File databaseFile = getDatabasePath(DATABASE_NAME);
        File parentDirectory = databaseFile.getParentFile();

        if (parentDirectory == null) {
            throw new IOException("Database directory is unavailable.");
        }

        if (!parentDirectory.exists()
                && !parentDirectory.mkdirs()
                && !parentDirectory.isDirectory()) {
            throw new IOException("Cannot create database directory.");
        }

        File temporaryFile = new File(
                parentDirectory,
                DATABASE_NAME + ".tmp"
        );

        File backupFile = new File(
                parentDirectory,
                DATABASE_NAME + ".bak"
        );

        deleteIfExists(temporaryFile);

        String[] assetPaths = {
                DATABASE_NAME,
                "database/" + DATABASE_NAME,
                "databases/" + DATABASE_NAME
        };

        boolean assetCopied = false;
        IOException assetError = null;

        for (String assetPath : assetPaths) {

            try (
                    InputStream inputStream = getAssets().open(assetPath);
                    FileOutputStream outputStream = new FileOutputStream(temporaryFile)
            ) {
                byte[] buffer = new byte[8192];
                int length;

                while ((length = inputStream.read(buffer)) > 0) {
                    outputStream.write(buffer, 0, length);
                }

                outputStream.flush();
                assetCopied = true;
                break;

            } catch (IOException e) {
                assetError = e;
                deleteIfExists(temporaryFile);

                Log.d(TAG, "Database asset not found at: " + assetPath);
            }
        }

        if (!assetCopied) {

            if (databaseFile.isFile()) {
                Log.w(TAG, "Using existing internal database.");
                return databaseFile;
            }

            throw new IOException(
                    "Database asset not found. Check the assets folder and filename.",
                    assetError
            );
        }

        if (!temporaryFile.isFile() || temporaryFile.length() == 0) {
            deleteIfExists(temporaryFile);
            throw new IOException("The database asset is empty.");
        }

        if (databaseFile.isFile()
                && filesAreEqual(databaseFile, temporaryFile)) {

            deleteIfExists(temporaryFile);
            return databaseFile;
        }

        Log.d(TAG, "Updated database found. Replacing internal database.");

        deleteIfExists(backupFile);

        boolean hadExistingDatabase = databaseFile.exists();

        if (hadExistingDatabase) {

            if (!databaseFile.isFile()) {
                deleteIfExists(temporaryFile);
                throw new IOException("Existing database path is not a file.");
            }

            if (!databaseFile.renameTo(backupFile)) {
                deleteIfExists(temporaryFile);
                throw new IOException("Cannot back up existing database.");
            }
        }

        if (!temporaryFile.renameTo(databaseFile)) {

            boolean restored = true;

            if (hadExistingDatabase) {
                restored = backupFile.renameTo(databaseFile);
            }

            deleteIfExists(temporaryFile);

            if (!restored) {
                throw new IOException(
                        "Database installation failed and backup restoration also failed."
                );
            }

            throw new IOException("Cannot install updated database.");
        }

        if (backupFile.exists()) {
            deleteIfExists(backupFile);
        }

        return databaseFile;
    }

    private void deleteIfExists(File file) throws IOException {
        if (file.exists() && !file.delete()) {
            throw new IOException(
                    "Cannot delete file: " + file.getAbsolutePath()
            );
        }
    }

    private boolean filesAreEqual(
            File firstFile,
            File secondFile
    ) throws IOException {

        if (firstFile.length() != secondFile.length()) {
            return false;
        }

        return MessageDigest.isEqual(
                calculateSha256(firstFile),
                calculateSha256(secondFile)
        );
    }

    private byte[] calculateSha256(File file) throws IOException {
        MessageDigest digest;

        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is not available.", e);
        }

        try (
                InputStream inputStream = new BufferedInputStream(
                        new FileInputStream(file)
                )
        ) {
            byte[] buffer = new byte[8192];
            int length;

            while ((length = inputStream.read(buffer)) != -1) {
                digest.update(buffer, 0, length);
            }
        }

        return digest.digest();
    }

    private String getColumnValue(
            Cursor cursor,
            String columnName
    ) {
        int columnIndex = cursor.getColumnIndex(columnName);

        if (columnIndex == -1 || cursor.isNull(columnIndex)) {
            return "";
        }

        return cursor.getString(columnIndex).trim();
    }

    private void displayGuides(String searchQuery) {
        layoutSurvivalGuideList.removeAllViews();

        String query = normalize(searchQuery);
        int displayedCount = 0;

        for (SurvivalGuide guide : survivalGuides) {

            if (matchesSearch(guide, query)) {
                View card = createGuideCard(guide);
                layoutSurvivalGuideList.addView(card);
                displayedCount++;
            }
        }

        boolean hasResults = displayedCount > 0;

        scrollSurvivalGuides.setVisibility(
                hasResults ? View.VISIBLE : View.GONE
        );

        layoutEmptyState.setVisibility(
                hasResults ? View.GONE : View.VISIBLE
        );
    }

    private boolean matchesSearch(
            SurvivalGuide guide,
            String query
    ) {
        if (query.isEmpty()) {
            return true;
        }

        String searchableText =
                guide.name + " " +
                        guide.category + " " +
                        guide.details + " " +
                        guide.information + " " +
                        guide.status + " " +
                        guide.tagalogVersion + " " +
                        guide.englishVersion;

        return normalize(searchableText).contains(query);
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }

        String normalized = Normalizer.normalize(
                value,
                Normalizer.Form.NFD
        );

        return normalized
                .replaceAll("\\p{M}+", "")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private View createGuideCard(SurvivalGuide guide) {
        View card = LayoutInflater.from(this).inflate(
                R.layout.item_survival_guide,
                layoutSurvivalGuideList,
                false
        );

        TextView txtGuideName = card.findViewById(R.id.txtGuideName);
        TextView txtGuideStatus = card.findViewById(R.id.txtGuideStatus);
        TextView txtGuideCategory = card.findViewById(R.id.txtGuideCategory);
        TextView txtGuideDetails = card.findViewById(R.id.txtGuideDetails);
        TextView btnSeeMore = card.findViewById(R.id.btnSeeMore);

        txtGuideName.setText(guide.name);

        String status = guide.status.isEmpty()
                ? getString(R.string.survival_guide_default_status)
                : guide.status;

        txtGuideStatus.setText(status);
        applyStatusStyle(txtGuideStatus, status);

        txtGuideCategory.setText(
                guide.category.isEmpty()
                        ? getString(R.string.survival_guide_default_category)
                        : guide.category
        );

        txtGuideDetails.setText(
                guide.details.isEmpty()
                        ? getString(R.string.survival_guide_no_highlights)
                        : guide.details
        );

        View.OnClickListener openGuide = v -> openGuideDetails(guide);

        card.setOnClickListener(openGuide);
        btnSeeMore.setOnClickListener(openGuide);

        return card;
    }

    private void applyStatusStyle(TextView textView, String status) {

        String normalizedStatus = status == null
                ? ""
                : status.trim().toLowerCase(Locale.ROOT);

        switch (normalizedStatus) {

            case "good":
                textView.setBackgroundResource(
                        R.drawable.bg_survival_status_good
                );
                textView.setTextColor(Color.WHITE);
                break;

            case "moderate":
                textView.setBackgroundResource(
                        R.drawable.bg_survival_status_moderate
                );
                textView.setTextColor(Color.parseColor("#3E2723"));
                break;

            case "complex":
                textView.setBackgroundResource(
                        R.drawable.bg_survival_status_complex
                );
                textView.setTextColor(Color.WHITE);
                break;

            default:
                textView.setBackgroundResource(
                        R.drawable.bg_survival_chip
                );
                textView.setTextColor(Color.parseColor("#315B3B"));
                break;
        }
    }

    private void openGuideDetails(SurvivalGuide guide) {
        Intent intent = new Intent(
                SurvivalGuideActivity.this,
                SurvivalGuideDetailActivity.class
        );

        intent.putExtra(EXTRA_NAME, guide.name);
        intent.putExtra(EXTRA_CATEGORY, guide.category);
        intent.putExtra(EXTRA_DETAILS, guide.details);
        intent.putExtra(EXTRA_INFORMATION, guide.information);
        intent.putExtra(EXTRA_STATUS, guide.status);
        intent.putExtra(EXTRA_TAGALOG, guide.tagalogVersion);
        intent.putExtra(EXTRA_ENGLISH, guide.englishVersion);

        startActivity(intent);
    }
}
