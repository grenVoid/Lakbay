package com.example.lakbay;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.Spanned;
import android.text.SpannedString;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.text.HtmlCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.exifinterface.media.ExifInterface;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatActivity extends ProtectedActivity {

    private static final String TAG = "ChatActivity";
    private static final long TYPEWRITER_SPEED = 40L;
    private static final long BOT_TYPEWRITER_SPEED = 12L;
    private static final long BOT_TYPING_DURATION = 3000L;
    private static final long BOT_TYPING_DOT_INTERVAL = 350L;

    private static final MathContext MATH_CONTEXT = new MathContext(34, RoundingMode.HALF_UP);

    private static final Pattern PERCENT_PATTERN = Pattern.compile(
            "(?i)\\b(\\d+(?:\\.\\d+)?)\\s*(?:%|percent|porsyento)\\s*(?:ng|of)\\s*(\\d+(?:\\.\\d+)?)\\b"
    );

    private static final Pattern OPERATOR_PATTERN = Pattern.compile(
            "(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)"
    );

    private TextView txtChatIntro;
    private EditText etChatMessage;
    private LinearLayout layoutMessages;
    private LinearLayout chatRoot;
    private ScrollView scrollChat;
    private ImageButton btnCamera;
    private MaterialButton btnSend;

    private int originalPaddingLeft;
    private int originalPaddingTop;
    private int originalPaddingRight;
    private int originalPaddingBottom;

    private PlantClassifier plantClassifier;
    private KnowledgeScriptEngine knowledgeScriptEngine;

    private ActivityResultLauncher<Intent> cameraLauncher;

    private final ExecutorService imageExecutor =
            Executors.newSingleThreadExecutor();

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private final ArrayDeque<BotMessage> botMessageQueue =
            new ArrayDeque<>();

    private File pendingPhotoFile;

    private volatile boolean modelReady = false;
    private volatile String modelInitializationError = null;

    private boolean cameraInProgress = false;
    private boolean messageProcessing = false;
    private boolean botTyping = false;

    private String introText = "";
    private int introCharacterIndex = 0;
    private boolean introAnimationFinished = false;
    private boolean introAnimationActive = false;

    private BotMessage activeBotMessage;
    private TextView activeBotMessageView;
    private TextView activeTypingIndicatorView;
    private Spanned activeBotText;
    private int activeBotCharacterCount;
    private int activeBotCharacterTotal;
    private long typingIndicatorStartedAt;

    private Runnable activeBotTypewriterRunnable;
    private Runnable activeTypingIndicatorRunnable;

    private final Runnable introTypewriterRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isActivityActive()
                    || !introAnimationActive
                    || txtChatIntro == null) {
                return;
            }

            if (introCharacterIndex < introText.length()) {
                introCharacterIndex++;

                txtChatIntro.setText(
                        introText.substring(0, introCharacterIndex)
                );

                mainHandler.postDelayed(
                        this,
                        TYPEWRITER_SPEED
                );
            } else {
                introAnimationFinished = true;
                introAnimationActive = false;
                mainHandler.removeCallbacks(this);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(
                getWindow(),
                false
        );

        cameraLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                this::handleCameraResult
        );

        setContentView(R.layout.activity_chat);

        initializeViews();
        setupKeyboardBehavior();
        loadIntroMessage();
        setupListeners();
        setupBackNavigation();
        initializeKnowledgeScriptEngine();
        initializePlantRecognition();
    }

    private void initializeViews() {
        txtChatIntro = findViewById(R.id.txtChatIntro);
        etChatMessage = findViewById(R.id.etChatMessage);
        layoutMessages = findViewById(R.id.layoutMessages);
        scrollChat = findViewById(R.id.scrollChat);
        chatRoot = findViewById(R.id.chatRoot);
        btnCamera = findViewById(R.id.btnCamera);
        btnSend = findViewById(R.id.btnSend);

        setCameraEnabled(true);
        setSendEnabled(true);
    }

    private void setupKeyboardBehavior() {
        originalPaddingLeft = chatRoot.getPaddingLeft();
        originalPaddingTop = chatRoot.getPaddingTop();
        originalPaddingRight = chatRoot.getPaddingRight();
        originalPaddingBottom = chatRoot.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(
                chatRoot,
                (view, windowInsets) -> {

                    Insets systemBars = windowInsets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    Insets imeInsets = windowInsets.getInsets(
                            WindowInsetsCompat.Type.ime()
                    );

                    boolean keyboardVisible =
                            windowInsets.isVisible(
                                    WindowInsetsCompat.Type.ime()
                            );

                    int bottomInset = keyboardVisible
                            ? Math.max(
                            systemBars.bottom,
                            imeInsets.bottom
                    )
                            : systemBars.bottom;

                    view.setPadding(
                            originalPaddingLeft + systemBars.left,
                            originalPaddingTop + systemBars.top,
                            originalPaddingRight + systemBars.right,
                            originalPaddingBottom + bottomInset
                    );

                    if (keyboardVisible) {
                        scrollToBottom();
                    }

                    return windowInsets;
                }
        );

        ViewCompat.requestApplyInsets(chatRoot);

        chatRoot.setFocusableInTouchMode(true);
        chatRoot.requestFocus();

        etChatMessage.setOnFocusChangeListener(
                (view, hasFocus) -> {
                    if (hasFocus) {
                        scrollToBottom();

                        scrollChat.postDelayed(
                                this::scrollToBottom,
                                250L
                        );
                    }
                }
        );

        etChatMessage.addTextChangedListener(
                new TextWatcher() {
                    @Override
                    public void beforeTextChanged(
                            CharSequence text,
                            int start,
                            int count,
                            int after
                    ) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence text,
                            int start,
                            int before,
                            int count
                    ) {
                        if (etChatMessage.hasFocus()) {
                            scrollToBottom();
                        }
                    }

                    @Override
                    public void afterTextChanged(Editable editable) {
                    }
                }
        );

        scrollChat.addOnLayoutChangeListener(
                (view,
                 left,
                 top,
                 right,
                 bottom,
                 oldLeft,
                 oldTop,
                 oldRight,
                 oldBottom) -> {

                    if (etChatMessage.hasFocus()
                            && (bottom != oldBottom
                            || top != oldTop
                            || right != oldRight
                            || left != oldLeft)) {

                        scrollToBottom();
                    }
                }
        );
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        if (etChatMessage != null
                                && etChatMessage.hasFocus()) {
                            hideChatKeyboard();
                        } else {
                            finish();
                        }
                    }
                }
        );
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN
                && etChatMessage != null
                && etChatMessage.hasFocus()) {

            Rect inputBounds = new Rect();

            etChatMessage.getGlobalVisibleRect(inputBounds);

            int touchX = (int) event.getRawX();
            int touchY = (int) event.getRawY();

            if (!inputBounds.contains(touchX, touchY)) {
                hideChatKeyboard();
            }
        }

        return super.dispatchTouchEvent(event);
    }

    private void hideChatKeyboard() {
        if (etChatMessage == null) {
            return;
        }

        InputMethodManager inputMethodManager =
                (InputMethodManager) getSystemService(
                        Context.INPUT_METHOD_SERVICE
                );

        if (inputMethodManager != null) {
            inputMethodManager.hideSoftInputFromWindow(
                    etChatMessage.getWindowToken(),
                    0
            );
        }

        etChatMessage.clearFocus();

        if (chatRoot != null) {
            chatRoot.requestFocus();
        }
    }

    private void loadIntroMessage() {
        introText = getString(R.string.chat_intro);
        introCharacterIndex = 0;
        introAnimationFinished = false;
        introAnimationActive = false;
        txtChatIntro.setText("");
    }

    private void setupListeners() {
        MaterialButton btnBack = findViewById(R.id.btnBack);

        btnBack.setOnClickListener(view -> finish());
        btnSend.setOnClickListener(view -> sendMessage());
        btnCamera.setOnClickListener(view -> openCamera());

        txtChatIntro.setClickable(false);
        txtChatIntro.setFocusable(false);
    }

    private void initializeKnowledgeScriptEngine() {
        try {
            knowledgeScriptEngine = new KnowledgeScriptEngine(
                    getApplicationContext()
            );

            Log.i(
                    TAG,
                    "Knowledge script engine ready. Scripts: "
                            + knowledgeScriptEngine.getScriptCount()
            );

        } catch (RuntimeException exception) {
            knowledgeScriptEngine = null;

            Log.e(
                    TAG,
                    "Unable to initialize knowledge script engine.",
                    exception
            );

            Toast.makeText(
                    this,
                    "Hindi ma-load ang conversation scripts. I-check ang KnowledgeScriptEngine.json sa assets.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void startIntroAnimation() {
        if (introAnimationFinished
                || introAnimationActive
                || !isActivityActive()) {
            return;
        }

        introAnimationActive = true;
        mainHandler.removeCallbacks(introTypewriterRunnable);
        mainHandler.post(introTypewriterRunnable);
    }

    private void stopIntroAnimation() {
        introAnimationActive = false;
        mainHandler.removeCallbacks(introTypewriterRunnable);
    }

    private void sendMessage() {
        String message = etChatMessage.getText()
                .toString()
                .trim();

        if (message.isEmpty()) {
            etChatMessage.setError(
                    getString(R.string.chat_input_hint)
            );
            return;
        }

        if (messageProcessing) {
            return;
        }

        addMessage(message);
        etChatMessage.setText("");

        messageProcessing = true;
        setSendEnabled(false);

        String mathAnswer = tryEvaluateBasicMath(message);
        if (mathAnswer != null) {
            showBotMessage(
                    mathAnswer,
                    this::finishMessageProcessing
            );
            return;
        }

        if (knowledgeScriptEngine == null) {
            showBotMessage(
                    KnowledgeScriptEngine.FALLBACK_RESPONSE,
                    this::finishMessageProcessing
            );
            return;
        }

        List<String> knowledgeEntries;

        try {
            knowledgeEntries =
                    knowledgeScriptEngine.retrieveAll(message);

        } catch (RuntimeException exception) {
            Log.e(
                    TAG,
                    "Unable to retrieve approved knowledge.",
                    exception
            );

            showBotMessage(
                    KnowledgeScriptEngine.FALLBACK_RESPONSE,
                    this::finishMessageProcessing
            );

            return;
        }

        if (knowledgeEntries.isEmpty()) {
            showBotMessage(
                    KnowledgeScriptEngine.FALLBACK_RESPONSE,
                    this::finishMessageProcessing
            );
            return;
        }

        String response = joinKnowledgeEntries(knowledgeEntries);

        if (response.trim().isEmpty()) {
            response = KnowledgeScriptEngine.FALLBACK_RESPONSE;
        }

        showBotMessage(
                response,
                this::finishMessageProcessing
        );
    }

    private String tryEvaluateBasicMath(String rawInput) {
        if (rawInput == null) {
            return null;
        }

        String normalized = rawInput.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }

        Matcher percentMatcher = PERCENT_PATTERN.matcher(normalized);
        if (percentMatcher.find()) {
            try {
                BigDecimal rate = new BigDecimal(percentMatcher.group(1));
                BigDecimal base = new BigDecimal(percentMatcher.group(2));
                BigDecimal result = rate
                        .multiply(base, MATH_CONTEXT)
                        .divide(BigDecimal.valueOf(100), MATH_CONTEXT);

                return "Sagot: " + formatBigDecimal(result)
                        + " (" + formatBigDecimal(rate) + "% ng " + formatBigDecimal(base) + ")";
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        String expr = normalized
                .replaceAll("\\b(?:plus|dagdag)\\b", " + ")
                .replaceAll("\\b(?:minus|bawas)\\b", " - ")
                .replaceAll("\\b(?:times|beses)\\b", " * ")
                .replaceAll("\\b(?:divide|hati)\\b", " / ")
                .replace('×', '*')
                .replace('÷', '/')
                .replace(",", "");

        if (!expr.matches(".*[0-9].*")) {
            return null;
        }

        Matcher opMatcher = OPERATOR_PATTERN.matcher(expr);
        if (!opMatcher.find()) {
            return null;
        }

        String stripped = expr
                .replaceAll("(?i)\\b(?:ano|ang|sagot|sa|compute|calculate|math|solve|is|equals|equal|=|\\?)\\b", " ")
                .replaceAll("[-+*/.\\d\\s]", "")
                .trim();
        if (!stripped.isEmpty()) {
            return null;
        }

        try {
            BigDecimal left = new BigDecimal(opMatcher.group(1));
            String op = opMatcher.group(2);
            BigDecimal right = new BigDecimal(opMatcher.group(3));
            BigDecimal result;

            switch (op) {
                case "+":
                    result = left.add(right, MATH_CONTEXT);
                    break;
                case "-":
                    result = left.subtract(right, MATH_CONTEXT);
                    break;
                case "*":
                    result = left.multiply(right, MATH_CONTEXT);
                    break;
                case "/":
                    if (right.compareTo(BigDecimal.ZERO) == 0) {
                        return "Hindi puwedeng mag-divide sa zero (0), ka-Lakbay.";
                    }
                    result = left.divide(right, MATH_CONTEXT);
                    break;
                default:
                    return null;
            }

            return "Sagot: " + formatBigDecimal(result);
        } catch (ArithmeticException | NumberFormatException ex) {
            return "Hindi ko na-compute ang expression na iyan nang maayos.";
        }
    }

    private String formatBigDecimal(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() < 0) {
            stripped = stripped.setScale(0);
        }
        return stripped.toPlainString();
    }

    private String joinKnowledgeEntries(List<String> knowledgeEntries) {
        StringBuilder response = new StringBuilder();

        for (String entry : knowledgeEntries) {
            if (entry == null || entry.trim().isEmpty()) {
                continue;
            }

            if (response.length() > 0) {
                response.append("\n\n");
            }

            response.append(entry.trim());
        }

        return response.toString();
    }

    private void finishMessageProcessing() {
        messageProcessing = false;
        setSendEnabled(true);
    }

    private void initializePlantRecognition() {
        modelReady = false;
        modelInitializationError = null;

        try {
            plantClassifier = new PlantClassifier(this);

            plantClassifier.initialize(
                    new PlantClassifier.InitializationCallback() {
                        @Override
                        public void onReady() {
                            runOnUiThread(() -> {
                                if (!isActivityActive()) {
                                    return;
                                }

                                modelReady = true;
                                modelInitializationError = null;

                                Log.d(
                                        TAG,
                                        "Plant recognition is ready."
                                );
                            });
                        }

                        @Override
                        public void onError(String message) {
                            runOnUiThread(() -> {
                                if (!isActivityActive()) {
                                    return;
                                }

                                modelReady = false;
                                modelInitializationError = message;

                                Log.e(
                                        TAG,
                                        "Plant model initialization failed: "
                                                + message
                                );

                                Toast.makeText(
                                        ChatActivity.this,
                                        "Plant recognition unavailable. "
                                                + message,
                                        Toast.LENGTH_LONG
                                ).show();
                            });
                        }
                    }
            );

        } catch (RuntimeException exception) {
            modelReady = false;
            modelInitializationError = exception.getMessage();

            Log.e(
                    TAG,
                    "Unable to initialize plant recognition.",
                    exception
            );
        }
    }

    private void openCamera() {
        if (cameraInProgress) {
            return;
        }

        try {
            File cameraDirectory = new File(
                    getCacheDir(),
                    "camera"
            );

            if (!cameraDirectory.exists()
                    && !cameraDirectory.mkdirs()) {
                throw new IOException(
                        "Unable to create camera storage."
                );
            }

            pendingPhotoFile = File.createTempFile(
                    "lakbay_plant_",
                    ".jpg",
                    cameraDirectory
            );

            Uri photoUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    pendingPhotoFile
            );

            Intent cameraIntent = new Intent(
                    MediaStore.ACTION_IMAGE_CAPTURE
            );

            cameraIntent.putExtra(
                    MediaStore.EXTRA_OUTPUT,
                    photoUri
            );

            cameraIntent.setClipData(
                    ClipData.newRawUri(
                            "Lakbay plant photo",
                            photoUri
                    )
            );

            cameraIntent.addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            );

            cameraInProgress = true;
            setCameraEnabled(false);

            cameraLauncher.launch(cameraIntent);

        } catch (
                IOException
                | ActivityNotFoundException
                | IllegalArgumentException
                | SecurityException exception
        ) {
            cameraInProgress = false;
            deletePendingPhoto();
            setCameraEnabled(true);

            Log.e(
                    TAG,
                    "Unable to open camera.",
                    exception
            );

            Toast.makeText(
                    this,
                    R.string.chat_camera_unavailable,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void handleCameraResult(ActivityResult result) {
        cameraInProgress = false;

        if (result.getResultCode() != RESULT_OK) {
            deletePendingPhoto();
            setCameraEnabled(true);

            Toast.makeText(
                    this,
                    R.string.plant_camera_cancelled,
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        File capturedPhoto = pendingPhotoFile;
        pendingPhotoFile = null;

        if (capturedPhoto == null
                || !capturedPhoto.exists()
                || capturedPhoto.length() == 0) {
            deleteFileSafely(capturedPhoto);
            setCameraEnabled(true);
            showBotMessage(getString(R.string.plant_camera_error));
            return;
        }

        setCameraEnabled(false);

        if (modelReady && plantClassifier != null) {
            showBotMessage(
                    getString(R.string.plant_analyzing)
            );

        } else {
            StringBuilder message = new StringBuilder();

            message.append(
                    "Nakuha ko ang picture mo, explorer! Pero hindi pa available ang local plant recognition model."
            );

            if (modelInitializationError != null
                    && !modelInitializationError.trim().isEmpty()) {
                message.append("\n\nReason: ");
                message.append(modelInitializationError);

            } else {
                message.append(
                        "\n\nMaaaring naglo-load pa ang model. Subukan ulit pagkatapos nitong matapos mag-initialize."
                );
            }

            message.append(
                    "\n\nHindi ko muna matutukoy ang plant mula sa picture."
            );

            showBotMessage(message.toString());
        }

        processCapturedImage(capturedPhoto);
    }

    private void processCapturedImage(File photoFile) {
        try {
            imageExecutor.execute(() -> {
                Bitmap image = null;
                boolean submittedToClassifier = false;

                try {
                    image = decodeCapturedImage(photoFile);

                    if (image == null) {
                        throw new IOException(
                                "Unable to decode captured image."
                        );
                    }

                    Bitmap displayThumbnail = createThumbnail(image);

                    runOnUiThread(() -> {
                        if (!isActivityActive()) {
                            recycleBitmap(displayThumbnail);
                            return;
                        }

                        addImageMessage(displayThumbnail);
                    });

                    if (!modelReady || plantClassifier == null) {
                        return;
                    }

                    Bitmap classificationBitmap = image;
                    image = null;

                    try {
                        plantClassifier.classify(
                                classificationBitmap,
                                new PlantClassifier.ResultCallback() {
                                    @Override
                                    public void onResults(
                                            List<PlantClassifier.PlantMatch> results
                                    ) {
                                        recycleBitmap(classificationBitmap);

                                        runOnUiThread(() -> {
                                            if (!isActivityActive()) {
                                                return;
                                            }

                                            showBotMessage(
                                                    buildPlantResponse(results)
                                            );

                                            setCameraEnabled(true);
                                        });
                                    }

                                    @Override
                                    public void onError(String message) {
                                        recycleBitmap(classificationBitmap);

                                        Log.e(
                                                TAG,
                                                "Plant classification failed: "
                                                        + message
                                        );

                                        runOnUiThread(() -> {
                                            if (!isActivityActive()) {
                                                return;
                                            }

                                            showBotMessage(
                                                    buildPlantErrorMessage(message)
                                            );

                                            setCameraEnabled(true);
                                        });
                                    }
                                }
                        );

                        submittedToClassifier = true;

                    } catch (RuntimeException exception) {
                        recycleBitmap(classificationBitmap);
                        throw exception;
                    }

                } catch (Exception exception) {
                    Log.e(
                            TAG,
                            "Image processing failed.",
                            exception
                    );

                    runOnUiThread(() -> {
                        if (!isActivityActive()) {
                            return;
                        }

                        showBotMessage(
                                buildPlantErrorMessage(
                                        exception.getMessage()
                                )
                        );

                        setCameraEnabled(true);
                    });

                } finally {
                    recycleBitmap(image);
                    deleteFileSafely(photoFile);

                    if (!submittedToClassifier) {
                        runOnUiThread(() -> {
                            if (isActivityActive()) {
                                setCameraEnabled(true);
                            }
                        });
                    }
                }
            });

        } catch (RuntimeException exception) {
            deleteFileSafely(photoFile);

            Log.e(
                    TAG,
                    "Unable to schedule image processing.",
                    exception
            );

            showBotMessage(
                    buildPlantErrorMessage(exception.getMessage())
            );

            setCameraEnabled(true);
        }
    }

    private String buildPlantErrorMessage(String reason) {
        StringBuilder message = new StringBuilder();

        message.append(
                getString(R.string.plant_camera_error)
        );

        if (reason != null && !reason.trim().isEmpty()) {
            message.append("\n\nDetails: ");
            message.append(reason);
        }

        message.append(
                "\n\nSubukan mong kumuha ulit ng malinaw na larawan."
        );

        return message.toString();
    }

    private Bitmap decodeCapturedImage(File file) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;

        BitmapFactory.decodeFile(
                file.getAbsolutePath(),
                bounds
        );

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException(
                    "Invalid captured image dimensions."
            );
        }

        int sampleSize = 1;

        int largestDimension = Math.max(
                bounds.outWidth,
                bounds.outHeight
        );

        while (largestDimension / sampleSize > 1600) {
            sampleSize *= 2;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;

        Bitmap bitmap = BitmapFactory.decodeFile(
                file.getAbsolutePath(),
                options
        );

        if (bitmap == null) {
            throw new IOException(
                    "Image decoding failed."
            );
        }

        try {
            ExifInterface exif = new ExifInterface(
                    file.getAbsolutePath()
            );

            Matrix matrix = new Matrix();

            if (exif.isFlipped()) {
                matrix.postScale(-1f, 1f);
            }

            int rotation = exif.getRotationDegrees();

            if (rotation != 0) {
                matrix.postRotate(rotation);
            }

            if (!matrix.isIdentity()) {
                Bitmap correctedBitmap = Bitmap.createBitmap(
                        bitmap,
                        0,
                        0,
                        bitmap.getWidth(),
                        bitmap.getHeight(),
                        matrix,
                        true
                );

                if (correctedBitmap != bitmap) {
                    recycleBitmap(bitmap);
                    bitmap = correctedBitmap;
                }
            }

            return bitmap;

        } catch (IOException | RuntimeException exception) {
            recycleBitmap(bitmap);
            throw exception;
        }
    }

    private Bitmap createThumbnail(Bitmap source) {
        float scale = Math.min(
                1f,
                Math.min(
                        240f / source.getWidth(),
                        240f / source.getHeight()
                )
        );

        int width = Math.max(
                1,
                Math.round(source.getWidth() * scale)
        );

        int height = Math.max(
                1,
                Math.round(source.getHeight() * scale)
        );

        Bitmap thumbnail = Bitmap.createScaledBitmap(
                source,
                width,
                height,
                true
        );

        if (thumbnail == source) {
            thumbnail = source.copy(
                    Bitmap.Config.ARGB_8888,
                    false
            );
        }

        if (thumbnail == null) {
            throw new IllegalStateException(
                    "Unable to create image thumbnail."
            );
        }

        return thumbnail;
    }

    private String buildPlantResponse(
            List<PlantClassifier.PlantMatch> results
    ) {
        if (!PlantClassifier.hasCandidate(results)) {
            return getString(R.string.plant_no_candidate);
        }

        PlantClassifier.PlantMatch best = results.get(0);
        boolean accepted = PlantClassifier.isAccepted(results);

        StringBuilder response = new StringBuilder();

        response.append(
                getString(
                        accepted
                                ? R.string.plant_possible_title
                                : R.string.plant_uncertain_title
                )
        );

        response.append("\n\n");

        response.append(
                getString(R.string.plant_name_label)
        );

        response.append(": ");
        response.append(best.getScientificName());
        response.append("\n");

        response.append(
                getString(R.string.plant_match_score_label)
        );

        response.append(": ");

        response.append(
                String.format(
                        Locale.getDefault(),
                        "%.1f%%",
                        best.getScorePercentage()
                )
        );

        response.append("\n\n");

        response.append(
                getString(R.string.plant_status_unverified)
        );

        response.append("\n\n");

        response.append(
                getString(R.string.plant_details_unavailable)
        );

        response.append("\n\n");

        response.append(
                getString(R.string.plant_toxicity_unavailable)
        );

        response.append("\n\n");

        response.append(
                getString(R.string.plant_safety_procedure)
        );

        if (!accepted && results.size() > 1) {
            response.append("\n\n");

            response.append(
                    getString(R.string.plant_candidates_label)
            );

            int limit = Math.min(3, results.size());

            for (int i = 1; i < limit; i++) {
                PlantClassifier.PlantMatch candidate = results.get(i);

                response.append("\n");
                response.append(candidate.getRank());
                response.append(". ");
                response.append(candidate.getScientificName());
                response.append(" (");

                response.append(
                        String.format(
                                Locale.getDefault(),
                                "%.1f%%",
                                candidate.getScorePercentage()
                        )
                );

                response.append(")");
            }
        }

        response.append("\n\n");
        response.append(
                "This is a visual candidate only. Do not consume an unidentified plant."
        );

        return response.toString();
    }

    private void addImageMessage(Bitmap thumbnail) {
        ImageView imageView = new ImageView(this);

        imageView.setImageBitmap(thumbnail);

        imageView.setContentDescription(
                getString(R.string.plant_image_description)
        );

        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setBackgroundResource(R.drawable.bg_feature_card);
        imageView.setClipToOutline(true);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        dp(220),
                        dp(180)
                );

        params.gravity = Gravity.END;
        params.bottomMargin = dp(12);

        imageView.setLayoutParams(params);

        layoutMessages.addView(imageView);
        scrollToBottom();
    }

    private void addMessage(String message) {
        TextView messageView = createMessageView(true);

        messageView.setText(message);

        layoutMessages.addView(messageView);
        scrollToBottom();
    }

    private TextView createMessageView(boolean isUser) {
        TextView messageView = new TextView(this);

        messageView.setTextSize(20);
        messageView.setPadding(
                dp(14),
                dp(12),
                dp(14),
                dp(12)
        );

        messageView.setMaxWidth(dp(290));

        messageView.setBackgroundResource(
                isUser
                        ? R.drawable.bg_feature_card
                        : R.drawable.bg_chat_bubble
        );

        messageView.setTextColor(
                getColor(
                        isUser
                                ? R.color.text_light
                                : R.color.text_dark
                )
        );

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        params.gravity = isUser
                ? Gravity.END
                : Gravity.START;

        params.bottomMargin = dp(12);

        messageView.setLayoutParams(params);

        return messageView;
    }

    private void showBotMessage(String message) {
        showBotMessage(message, null);
    }

    private void showBotMessage(
            String message,
            Runnable onComplete
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post(
                    () -> showBotMessage(message, onComplete)
            );
            return;
        }

        if (!isActivityActive()) {
            return;
        }

        if (message == null || message.trim().isEmpty()) {
            if (onComplete != null) {
                onComplete.run();
            }
            return;
        }

        botMessageQueue.addLast(
                new BotMessage(message, onComplete)
        );

        startNextBotMessage();
    }

    private void startNextBotMessage() {
        if (botTyping
                || botMessageQueue.isEmpty()
                || !isActivityActive()) {
            return;
        }

        botTyping = true;
        activeBotMessage = botMessageQueue.removeFirst();

        activeTypingIndicatorView = createMessageView(false);
        activeTypingIndicatorView.setTextSize(24);
        activeTypingIndicatorView.setGravity(Gravity.CENTER_VERTICAL);
        activeTypingIndicatorView.setMinWidth(dp(64));
        activeTypingIndicatorView.setText("•");

        layoutMessages.addView(activeTypingIndicatorView);

        scrollToBottom();

        typingIndicatorStartedAt = SystemClock.uptimeMillis();

        activeTypingIndicatorRunnable =
                this::updateTypingIndicator;

        mainHandler.post(activeTypingIndicatorRunnable);
    }

    private void updateTypingIndicator() {
        if (!isActivityActive()
                || activeTypingIndicatorView == null
                || activeBotMessage == null) {
            return;
        }

        long elapsed = SystemClock.uptimeMillis()
                - typingIndicatorStartedAt;

        if (elapsed >= BOT_TYPING_DURATION) {
            mainHandler.removeCallbacks(
                    activeTypingIndicatorRunnable
            );

            layoutMessages.removeView(activeTypingIndicatorView);

            activeTypingIndicatorView = null;
            activeTypingIndicatorRunnable = null;

            startBotTextAnimation();
            return;
        }

        int dotCount = (int) (
                elapsed / BOT_TYPING_DOT_INTERVAL
        ) % 3 + 1;

        if (dotCount == 1) {
            activeTypingIndicatorView.setText("•");
        } else if (dotCount == 2) {
            activeTypingIndicatorView.setText("••");
        } else {
            activeTypingIndicatorView.setText("•••");
        }

        long remaining = BOT_TYPING_DURATION - elapsed;

        mainHandler.postDelayed(
                activeTypingIndicatorRunnable,
                Math.min(BOT_TYPING_DOT_INTERVAL, remaining)
        );
    }

    private void startBotTextAnimation() {
        if (activeBotMessage == null
                || !isActivityActive()) {
            return;
        }

        Spanned parsedText = HtmlCompat.fromHtml(
                activeBotMessage.text.replace("\n", "<br/>"),
                HtmlCompat.FROM_HTML_MODE_LEGACY
        );

        activeBotText = new SpannedString(parsedText);

        activeBotCharacterCount = 0;

        activeBotCharacterTotal = Character.codePointCount(
                activeBotText,
                0,
                activeBotText.length()
        );

        activeBotMessageView = createMessageView(false);
        activeBotMessageView.setText("");

        layoutMessages.addView(activeBotMessageView);

        scrollToBottom();

        activeBotTypewriterRunnable =
                this::typeNextBotCharacter;

        mainHandler.post(activeBotTypewriterRunnable);
    }

    private void typeNextBotCharacter() {
        if (!isActivityActive()
                || activeBotText == null
                || activeBotMessageView == null) {
            return;
        }

        if (activeBotCharacterCount >= activeBotCharacterTotal) {
            finishCurrentBotMessage();
            return;
        }

        int visibleEnd = Character.offsetByCodePoints(
                activeBotText,
                0,
                activeBotCharacterCount + 1
        );

        activeBotMessageView.setText(
                activeBotText.subSequence(0, visibleEnd)
        );

        activeBotCharacterCount++;

        scrollToBottom();

        if (activeBotCharacterCount >= activeBotCharacterTotal) {
            finishCurrentBotMessage();
        } else {
            mainHandler.postDelayed(
                    activeBotTypewriterRunnable,
                    BOT_TYPEWRITER_SPEED
            );
        }
    }

    private void finishCurrentBotMessage() {
        BotMessage completedMessage = activeBotMessage;

        if (activeBotTypewriterRunnable != null) {
            mainHandler.removeCallbacks(
                    activeBotTypewriterRunnable
            );
        }

        activeBotMessage = null;
        activeBotMessageView = null;
        activeBotText = null;
        activeBotCharacterCount = 0;
        activeBotCharacterTotal = 0;
        activeBotTypewriterRunnable = null;
        botTyping = false;

        if (completedMessage != null
                && completedMessage.onComplete != null) {
            completedMessage.onComplete.run();
        }

        startNextBotMessage();
    }

    private void setCameraEnabled(boolean enabled) {
        if (btnCamera == null) {
            return;
        }

        btnCamera.setEnabled(enabled);
        btnCamera.setAlpha(enabled ? 1f : 0.5f);
    }

    private void setSendEnabled(boolean enabled) {
        if (btnSend == null) {
            return;
        }

        btnSend.setEnabled(enabled);
        btnSend.setAlpha(enabled ? 1f : 0.5f);
    }

    private void scrollToBottom() {
        if (scrollChat != null) {
            scrollChat.post(
                    () -> scrollChat.fullScroll(View.FOCUS_DOWN)
            );
        }
    }

    private boolean isActivityActive() {
        return !isFinishing() && !isDestroyed();
    }

    private void deletePendingPhoto() {
        if (pendingPhotoFile != null) {
            deleteFileSafely(pendingPhotoFile);
            pendingPhotoFile = null;
        }
    }

    private void deleteFileSafely(File file) {
        if (file == null || !file.exists()) {
            return;
        }

        boolean deleted = file.delete();

        if (!deleted && file.exists()) {
            Log.w(
                    TAG,
                    "Unable to delete temporary file: " + file.getName()
            );
        }
    }

    private void recycleBitmap(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    private int dp(float value) {
        return (int) (
                value * getResources().getDisplayMetrics().density
        );
    }

    @Override
    protected void onResume() {
        super.onResume();
        startIntroAnimation();
    }

    @Override
    protected void onPause() {
        stopIntroAnimation();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        modelReady = false;
        cameraInProgress = false;

        stopIntroAnimation();

        if (activeBotTypewriterRunnable != null) {
            mainHandler.removeCallbacks(
                    activeBotTypewriterRunnable
            );
        }

        if (activeTypingIndicatorRunnable != null) {
            mainHandler.removeCallbacks(
                    activeTypingIndicatorRunnable
            );
        }

        if (activeTypingIndicatorView != null) {
            layoutMessages.removeView(activeTypingIndicatorView);
        }

        botMessageQueue.clear();
        activeBotMessage = null;
        activeBotMessageView = null;
        activeTypingIndicatorView = null;
        activeBotText = null;
        activeBotTypewriterRunnable = null;
        activeTypingIndicatorRunnable = null;
        botTyping = false;

        mainHandler.removeCallbacksAndMessages(null);

        deletePendingPhoto();

        imageExecutor.shutdownNow();

        if (plantClassifier != null) {
            plantClassifier.close();
            plantClassifier = null;
        }

        super.onDestroy();
    }

    private static final class BotMessage {

        final String text;
        final Runnable onComplete;

        BotMessage(
                String text,
                Runnable onComplete
        ) {
            this.text = text;
            this.onComplete = onComplete;
        }
    }
}