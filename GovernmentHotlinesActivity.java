
package com.example.lakbay;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Locale;

public class GovernmentHotlinesActivity extends AppCompatActivity {

    private static final int ACTION_DIAL = 1;
    private static final int ACTION_TEXT = 2;

    private EditText inputHotlineSearch;

    private LinearLayout governmentHotlinesContainer;

    private TextView txtNoHotlinesFound;

    private final ArrayList<Hotline> allHotlines =
            new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!AccountSessionManager.enforceAccess(this)) {
            return;
        }

        setContentView(R.layout.activity_government_hotlines);

        initializeViews();
        loadHotlineDirectory();
        setupListeners();
        displayHotlines("");
    }

    private void initializeViews() {

        inputHotlineSearch =
                findViewById(R.id.inputHotlineSearch);

        governmentHotlinesContainer =
                findViewById(R.id.governmentHotlinesContainer);

        txtNoHotlinesFound =
                findViewById(R.id.txtNoHotlinesFound);
    }

    private void setupListeners() {

        findViewById(R.id.btnGovernmentHotlinesBack)
                .setOnClickListener(view -> finish());

        findViewById(R.id.btnCall911)
                .setOnClickListener(view ->
                        openDialer("911")
                );

        inputHotlineSearch.addTextChangedListener(
                new TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence sequence,
                            int start,
                            int count,
                            int after
                    ) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence sequence,
                            int start,
                            int before,
                            int count
                    ) {

                        displayHotlines(
                                sequence.toString()
                        );
                    }

                    @Override
                    public void afterTextChanged(Editable editable) {
                    }
                }
        );
    }

    private void loadHotlineDirectory() {

        allHotlines.clear();

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_ndrrmc,
                        R.string.government_hotlines_ndrrmc_description,
                        R.string.government_hotlines_ndrrmc_trunk,
                        "(02) 8911-5061",
                        "0289115061",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_ndrrmc,
                        R.string.government_hotlines_ndrrmc_description,
                        R.string.government_hotlines_ndrrmc_ops,
                        "(02) 8911-1406",
                        "0289111406",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_ndrrmc,
                        R.string.government_hotlines_ndrrmc_description,
                        R.string.government_hotlines_ndrrmc_ops,
                        "(02) 8912-2665",
                        "0289122665",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_ndrrmc,
                        R.string.government_hotlines_ndrrmc_description,
                        R.string.government_hotlines_ndrrmc_ops,
                        "(02) 8912-5668",
                        "0289125668",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_ndrrmc,
                        R.string.government_hotlines_ndrrmc_description,
                        R.string.government_hotlines_ndrrmc_ops,
                        "(02) 8911-1873",
                        "0289111873",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_bfp,
                        R.string.government_hotlines_bfp_description,
                        R.string.government_hotlines_bfp_contact,
                        "(02) 8426-0219",
                        "0284260219",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_bfp,
                        R.string.government_hotlines_bfp_description,
                        R.string.government_hotlines_bfp_contact,
                        "(02) 8426-0246",
                        "0284260246",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_pcg,
                        R.string.government_hotlines_pcg_description,
                        R.string.government_hotlines_pcg_contact,
                        "(02) 8527-8481",
                        "0285278481",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_pcg,
                        R.string.government_hotlines_pcg_description,
                        R.string.government_hotlines_pcg_contact,
                        "(02) 8527-3877",
                        "0285273877",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_pcg,
                        R.string.government_hotlines_pcg_description,
                        R.string.government_hotlines_pcg_text,
                        "0917-724-3682",
                        "09177243682",
                        ACTION_TEXT,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_pcg,
                        R.string.government_hotlines_pcg_description,
                        R.string.government_hotlines_pcg_text,
                        "0918-967-4697",
                        "09189674697",
                        ACTION_TEXT,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_dswd,
                        R.string.government_hotlines_dswd_description,
                        R.string.government_hotlines_dswd_dru,
                        "(02) 8856-3665",
                        "0288563665",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_dswd,
                        R.string.government_hotlines_dswd_description,
                        R.string.government_hotlines_dswd_dru,
                        "(02) 8852-8081",
                        "0288528081",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_dswd,
                        R.string.government_hotlines_dswd_description,
                        R.string.government_hotlines_dswd_text,
                        "0918-912-2813",
                        "09189122813",
                        ACTION_TEXT,
                        R.string.government_hotlines_scope_national
                )
        );

        allHotlines.add(
                new Hotline(
                        R.string.government_hotlines_mmda,
                        R.string.government_hotlines_mmda_description,
                        R.string.government_hotlines_mmda_contact,
                        "136",
                        "136",
                        ACTION_DIAL,
                        R.string.government_hotlines_scope_metro
                )
        );
    }

    private void displayHotlines(String query) {

        governmentHotlinesContainer.removeAllViews();

        String search = query == null
                ? ""
                : query.trim().toLowerCase(Locale.ROOT);

        String normalizedSearch =
                normalizeSearchText(search);

        int displayedCount = 0;

        for (Hotline hotline : allHotlines) {

            String agency = getString(hotline.agencyResource);
            String description = getString(hotline.descriptionResource);
            String contactLabel = getString(hotline.contactLabelResource);
            String scope = getString(hotline.scopeResource);

            String searchableText =
                    agency + " "
                            + description + " "
                            + contactLabel + " "
                            + hotline.displayNumber + " "
                            + hotline.actionNumber + " "
                            + scope;

            boolean matches;

            if (search.isEmpty()) {

                matches = true;

            } else {

                matches =
                        searchableText.toLowerCase(Locale.ROOT)
                                .contains(search)
                                || normalizeSearchText(searchableText)
                                .contains(normalizedSearch);
            }

            if (!matches) {
                continue;
            }

            addHotlineCard(hotline);

            displayedCount++;
        }

        txtNoHotlinesFound.setVisibility(
                displayedCount == 0
                        ? View.VISIBLE
                        : View.GONE
        );
    }

    private String normalizeSearchText(String value) {

        if (value == null) {
            return "";
        }

        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private void addHotlineCard(Hotline hotline) {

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
                dp(14)
        );

        TextView agency = new TextView(this);

        agency.setText(
                hotline.agencyResource
        );

        agency.setTextColor(0xFF183D2B);
        agency.setTextSize(16);
        agency.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        TextView description = new TextView(this);

        description.setText(
                hotline.descriptionResource
        );

        description.setTextColor(0xFF526257);
        description.setTextSize(12);
        description.setPadding(0, dp(5), 0, dp(8));

        TextView contactLabel = new TextView(this);

        contactLabel.setText(
                hotline.contactLabelResource
        );

        contactLabel.setTextColor(0xFF65736A);
        contactLabel.setTextSize(11);
        contactLabel.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        TextView number = new TextView(this);

        number.setText(
                hotline.displayNumber
        );

        number.setTextColor(0xFF285C3D);
        number.setTextSize(21);
        number.setTypeface(
                null,
                android.graphics.Typeface.BOLD
        );

        TextView scope = new TextView(this);

        scope.setText(
                hotline.scopeResource
        );

        scope.setTextColor(0xFF65736A);
        scope.setTextSize(11);
        scope.setPadding(0, dp(4), 0, 0);

        LinearLayout actions = new LinearLayout(this);

        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        MaterialButton actionButton = createActionButton(
                hotline.actionType == ACTION_TEXT
                        ? R.string.government_hotlines_text
                        : R.string.government_hotlines_call,
                0xFF285C3D
        );

        MaterialButton copyButton = createActionButton(
                R.string.government_hotlines_copy,
                0xFF54715D
        );

        LinearLayout.LayoutParams actionParams =
                new LinearLayout.LayoutParams(
                        0,
                        dp(40),
                        1
                );

        actionParams.setMarginEnd(dp(5));

        actions.addView(
                actionButton,
                actionParams
        );

        LinearLayout.LayoutParams copyParams =
                new LinearLayout.LayoutParams(
                        0,
                        dp(40),
                        1
                );

        copyParams.setMarginStart(dp(5));

        actions.addView(
                copyButton,
                copyParams
        );

        actionButton.setOnClickListener(
                view -> openHotlineAction(hotline)
        );

        copyButton.setOnClickListener(
                view -> copyHotlineNumber(hotline.displayNumber)
        );

        LinearLayout.LayoutParams actionRowParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        actionRowParams.topMargin = dp(12);

        content.addView(agency);
        content.addView(description);
        content.addView(contactLabel);
        content.addView(number);
        content.addView(scope);

        content.addView(
                actions,
                actionRowParams
        );

        card.addView(content);

        governmentHotlinesContainer.addView(card);
    }

    private MaterialButton createActionButton(
            int textResource,
            int backgroundColor
    ) {

        MaterialButton button = new MaterialButton(this);

        button.setText(textResource);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setMinHeight(dp(40));
        button.setMinimumHeight(dp(40));
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setCornerRadius(dp(10));

        button.setBackgroundTintList(
                ColorStateList.valueOf(backgroundColor)
        );

        button.setTextColor(0xFFFFFFFF);

        return button;
    }

    private void openHotlineAction(Hotline hotline) {

        Intent intent;

        if (hotline.actionType == ACTION_TEXT) {

            intent = new Intent(
                    Intent.ACTION_SENDTO,
                    Uri.parse("smsto:" + hotline.actionNumber)
            );

        } else {

            intent = new Intent(
                    Intent.ACTION_DIAL,
                    Uri.fromParts(
                            "tel",
                            hotline.actionNumber,
                            null
                    )
            );
        }

        try {

            startActivity(intent);

        } catch (ActivityNotFoundException exception) {

            Toast.makeText(
                    this,
                    hotline.actionType == ACTION_TEXT
                            ? R.string.government_hotlines_sms_unavailable
                            : R.string.government_hotlines_dialer_unavailable,
                    Toast.LENGTH_LONG
            ).show();

        } catch (Exception exception) {

            Toast.makeText(
                    this,
                    R.string.government_hotlines_action_failed,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void openDialer(String phoneNumber) {

        Intent intent = new Intent(
                Intent.ACTION_DIAL,
                Uri.fromParts(
                        "tel",
                        phoneNumber,
                        null
                )
        );

        try {

            startActivity(intent);

        } catch (ActivityNotFoundException exception) {

            Toast.makeText(
                    this,
                    R.string.government_hotlines_dialer_unavailable,
                    Toast.LENGTH_LONG
            ).show();

        } catch (Exception exception) {

            Toast.makeText(
                    this,
                    R.string.government_hotlines_action_failed,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void copyHotlineNumber(String number) {

        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(
                        CLIPBOARD_SERVICE
                );

        if (clipboard == null) {

            Toast.makeText(
                    this,
                    R.string.government_hotlines_action_failed,
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        ClipData clip = ClipData.newPlainText(
                getString(R.string.government_hotlines_title),
                number
        );

        clipboard.setPrimaryClip(clip);

        Toast.makeText(
                this,
                R.string.government_hotlines_copied,
                Toast.LENGTH_SHORT
        ).show();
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
        }
    }

    private static class Hotline {

        final int agencyResource;
        final int descriptionResource;
        final int contactLabelResource;

        final String displayNumber;
        final String actionNumber;

        final int actionType;
        final int scopeResource;

        Hotline(
                int agencyResource,
                int descriptionResource,
                int contactLabelResource,
                String displayNumber,
                String actionNumber,
                int actionType,
                int scopeResource
        ) {

            this.agencyResource = agencyResource;
            this.descriptionResource = descriptionResource;
            this.contactLabelResource = contactLabelResource;
            this.displayNumber = displayNumber;
            this.actionNumber = actionNumber;
            this.actionType = actionType;
            this.scopeResource = scopeResource;
        }
    }
}
