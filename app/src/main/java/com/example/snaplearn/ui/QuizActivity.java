package com.example.snaplearn.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.snaplearn.R;
import com.example.snaplearn.data.AppDatabase;
import com.example.snaplearn.data.CloudSync;
import com.example.snaplearn.data.SavedWord;
import com.example.snaplearn.data.VocabRepository;
import com.example.snaplearn.util.Prefs;
import com.example.snaplearn.util.Review;
import com.example.snaplearn.util.Speaker;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ôn tập từ vựng, dùng các từ đã lưu trong sổ. Mỗi câu hỏi được chọn ngẫu nhiên trong 11 dạng:
 * trắc nghiệm (6 dạng), gõ từ (4 dạng) và sắp xếp chữ cái (1 dạng).
 *
 * <p>Trạng thái bài làm nằm trong {@link QuizState} (ViewModel) nên xoay màn hình hoặc đổi
 * sáng/tối không làm mất câu hỏi, điểm số và đáp án đang chọn dở.
 */
public class QuizActivity extends AppCompatActivity {

    private static final int MAX_QUESTIONS = 10;
    private static final int OPTIONS = 4;

    // ---- Trắc nghiệm
    private static final int T_PHOTO_TO_WORD = 0;     // nhìn ảnh, chọn từ tiếng Anh
    private static final int T_WORD_TO_MEANING = 1;   // thấy từ tiếng Anh, chọn nghĩa tiếng Việt
    private static final int T_LISTEN_TO_WORD = 2;    // nghe phát âm, chọn từ tiếng Anh
    private static final int T_MEANING_TO_WORD = 3;   // thấy nghĩa tiếng Việt, chọn từ tiếng Anh
    private static final int T_FILL_SENTENCE = 4;     // điền từ còn thiếu vào câu ví dụ
    private static final int T_TRUE_FALSE = 5;        // nghĩa đã cho đúng hay sai
    // ---- Gõ từ
    private static final int T_TYPE_FROM_MEANING = 6; // thấy nghĩa, gõ từ tiếng Anh
    private static final int T_TYPE_FROM_PHOTO = 7;   // nhìn ảnh, gõ từ tiếng Anh
    private static final int T_TYPE_FROM_AUDIO = 8;   // nghe, gõ lại từ (chính tả)
    private static final int T_MISSING_LETTERS = 9;   // từ bị che bớt chữ cái, gõ lại cả từ
    // ---- Sắp xếp
    private static final int T_UNSCRAMBLE = 10;       // sắp xếp chữ cái bị xáo trộn

    /** Từ chỉ gồm chữ cái, dài 3-10: đủ điều kiện làm bài sắp xếp chữ cái. */
    private static final Pattern SINGLE_WORD = Pattern.compile("[A-Za-z]{3,10}");

    private static final int GREEN = Color.parseColor("#2E7D32");
    private static final int RED = Color.parseColor("#C62828");

    static class Question {
        int type;
        SavedWord word;
        List<String> options = new ArrayList<>();
        int correctIndex;
        String sentence;   // T_FILL_SENTENCE: câu đã khoét chỗ trống
        String claim;      // T_TRUE_FALSE: nghĩa được đưa ra
        String pattern;    // T_TYPE_*, T_MISSING_LETTERS: mẫu chữ cái, vd "c _ a _ r"
        String scrambled;  // T_UNSCRAMBLE: chữ cái đã xáo trộn
    }

    /** Toàn bộ trạng thái bài làm; sống sót qua xoay màn hình. */
    public static class QuizState extends ViewModel {
        List<SavedWord> saved = new ArrayList<>();
        final List<String[]> commonPool = new ArrayList<>(); // {en, vi} từ COCO (đời thường)
        final List<String[]> widePool = new ArrayList<>();   // {en, vi} từ ImageNet
        List<Question> questions = new ArrayList<>();
        int current, score;
        boolean loading, loaded, started, finished;
        boolean ttsToastShown;

        // Trạng thái của câu hiện tại
        boolean answered, lastCorrect;
        int chosenIndex = -1;
        String lastCorrectText = "";
        final List<Integer> usedLetters = new ArrayList<>(); // vị trí nút chữ cái đã bấm, theo thứ tự

        /** Activity hiện tại đăng ký để biết khi nào dữ liệu nạp xong. */
        Runnable onLoaded;
    }

    private TextView tvProgress, tvQuestion, tvWordBig, tvPhonetic, tvFeedback, tvScore, tvResultMsg, tvEmoji;
    private TextView tvBuilt;
    private ImageView ivPhoto;
    private View layoutEmpty, groupQuiz, groupResult, groupType, groupScramble;
    private LinearProgressIndicator progressBar;
    private Button btnListen, btnNext, btnRetry, btnExit;
    private MaterialButton btnCheck, btnUndo, btnClearAll;
    private MaterialButton[] optionButtons;
    private EditText etAnswer;
    private GridLayout glLetters;
    private ColorStateList defaultTint, defaultTextColor, defaultStroke;

    private final Random random = new Random();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable loadedListener = this::showCurrent;
    private Speaker speaker;
    private QuizState st;

    // Trạng thái bài sắp xếp chữ cái (dựng lại từ st.usedLetters khi xoay màn hình)
    private final StringBuilder built = new StringBuilder();
    private final List<MaterialButton> letterButtons = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quiz);
        findViewById(R.id.btnBack).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        st = new ViewModelProvider(this).get(QuizState.class);

        tvProgress = findViewById(R.id.tvProgress);
        progressBar = findViewById(R.id.progressBar);
        layoutEmpty = findViewById(R.id.layoutEmpty);
        tvQuestion = findViewById(R.id.tvQuestion);
        tvWordBig = findViewById(R.id.tvWordBig);
        tvPhonetic = findViewById(R.id.tvPhonetic);
        tvFeedback = findViewById(R.id.tvFeedback);
        tvScore = findViewById(R.id.tvScore);
        tvResultMsg = findViewById(R.id.tvResultMsg);
        tvEmoji = findViewById(R.id.tvEmoji);
        ivPhoto = findViewById(R.id.ivPhoto);
        groupQuiz = findViewById(R.id.groupQuiz);
        groupResult = findViewById(R.id.groupResult);
        groupType = findViewById(R.id.groupType);
        groupScramble = findViewById(R.id.groupScramble);
        tvBuilt = findViewById(R.id.tvBuilt);
        glLetters = findViewById(R.id.glLetters);
        etAnswer = findViewById(R.id.etAnswer);
        btnListen = findViewById(R.id.btnListen);
        btnNext = findViewById(R.id.btnNext);
        btnRetry = findViewById(R.id.btnRetry);
        btnExit = findViewById(R.id.btnExit);
        btnCheck = findViewById(R.id.btnCheck);
        btnUndo = findViewById(R.id.btnUndo);
        btnClearAll = findViewById(R.id.btnClearAll);
        optionButtons = new MaterialButton[]{
                findViewById(R.id.btnOpt1), findViewById(R.id.btnOpt2),
                findViewById(R.id.btnOpt3), findViewById(R.id.btnOpt4)};

        defaultTint = optionButtons[0].getBackgroundTintList();
        defaultTextColor = optionButtons[0].getTextColors();
        defaultStroke = optionButtons[0].getStrokeColor();

        speaker = Speaker.getInstance(this);

        for (int i = 0; i < optionButtons.length; i++) {
            final int index = i;
            optionButtons[i].setOnClickListener(v -> onAnswer(index));
        }
        btnListen.setOnClickListener(v -> {
            if (!st.started || st.current >= st.questions.size()) return;
            if (!speaker.speak(spoken(st.questions.get(st.current).word.en))) {
                Toast.makeText(this, R.string.msg_no_tts, Toast.LENGTH_LONG).show();
            }
        });
        btnNext.setOnClickListener(v -> nextQuestion());
        btnRetry.setOnClickListener(v -> startQuiz());
        btnExit.setOnClickListener(v -> finish());

        // Nút Kiểm tra dùng chung cho dạng gõ từ và dạng sắp xếp chữ cái
        btnCheck.setOnClickListener(v -> {
            if (st.answered || st.current >= st.questions.size()) return;
            Question q = st.questions.get(st.current);
            submitText(q.type == T_UNSCRAMBLE ? built.toString() : etAnswer.getText().toString());
        });
        etAnswer.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                btnCheck.performClick();
                return true;
            }
            return false;
        });
        btnUndo.setOnClickListener(v -> undoLetter());
        btnClearAll.setOnClickListener(v -> {
            while (!st.usedLetters.isEmpty() && !st.answered) undoLetter();
        });

        if (st.loaded) {
            showCurrent();
        } else {
            st.onLoaded = loadedListener;
            loadData();
        }
    }

    // ------------------------------------------------------------------ Nạp dữ liệu

    /** Đọc sổ từ vựng và kho từ làm đáp án gây nhiễu ở luồng riêng (không chặn luồng DB chung). */
    private void loadData() {
        if (st.loading) return; // đã có luồng nạp từ lần mở trước (xoay màn hình giữa chừng)
        st.loading = true;
        final Context app = getApplicationContext();
        final QuizState state = st;
        new Thread(() -> {
            List<SavedWord> usable = new ArrayList<>();
            List<String[]> common = new ArrayList<>();
            List<String[]> wide = new ArrayList<>();
            try {
                for (SavedWord w : AppDatabase.get(app).savedWordDao().getAll()) {
                    // bỏ từ thiếu dữ liệu (vd. document Firestore thiếu trường) để khỏi NPE
                    if (w.en != null && !w.en.trim().isEmpty() && w.vi != null && !w.vi.trim().isEmpty()) {
                        usable.add(w);
                    }
                }
                common = loadPool(app, "coco_vocab.json", 10000);
                wide = loadPool(app, "vocab.json", 0);
            } catch (Exception ignored) {
                // lỗi DB: coi như sổ trống
            }
            final List<SavedWord> fUsable = usable;
            final List<String[]> fCommon = common;
            final List<String[]> fWide = wide;
            new Handler(Looper.getMainLooper()).post(() -> {
                state.saved = fUsable;
                state.commonPool.addAll(fCommon);
                state.widePool.addAll(fWide);
                state.loaded = true;
                state.loading = false;
                if (state.onLoaded != null) state.onLoaded.run();
            });
        }, "quiz-load").start();
    }

    private static List<String[]> loadPool(Context context, String file, int keyOffset) {
        List<String[]> pool = new ArrayList<>();
        try {
            for (VocabRepository.Entry e : new VocabRepository(context, file, keyOffset).all()) {
                pool.add(new String[]{e.en, e.vi});
            }
        } catch (Exception ignored) {
            // thiếu file thì chỉ dùng từ trong sổ
        }
        return pool;
    }

    /** Vẽ lại đúng màn hình hiện tại (lần đầu, hoặc sau khi xoay màn hình). */
    private void showCurrent() {
        if (st.saved.isEmpty()) {
            showEmpty();
        } else if (!st.started) {
            startQuiz();
        } else if (st.finished) {
            showResult();
        } else {
            showQuestion(true);
        }
    }

    private void showEmpty() {
        groupResult.setVisibility(View.GONE);
        groupQuiz.setVisibility(View.GONE);
        tvProgress.setVisibility(View.GONE);
        progressBar.setVisibility(View.GONE);
        layoutEmpty.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ Tạo câu hỏi

    private void startQuiz() {
        if (st.saved.isEmpty()) {
            showEmpty();
            return;
        }
        // Ôn tập thông minh: ưu tiên từ đã đến hạn và từ hay làm sai
        List<SavedWord> picked = Review.pick(st.saved, MAX_QUESTIONS, System.currentTimeMillis(), random);
        st.questions = new ArrayList<>();
        for (SavedWord w : picked) st.questions.add(buildQuestion(w));
        st.current = 0;
        st.score = 0;
        st.started = true;
        st.finished = false;
        resetQuestionState();
        showQuestion(false);
    }

    private void resetQuestionState() {
        st.answered = false;
        st.lastCorrect = false;
        st.chosenIndex = -1;
        st.lastCorrectText = "";
        st.usedLetters.clear();
    }

    private static boolean isChoice(int type) {
        return type != T_TYPE_FROM_MEANING && type != T_TYPE_FROM_PHOTO
                && type != T_TYPE_FROM_AUDIO && type != T_MISSING_LETTERS && type != T_UNSCRAMBLE;
    }

    private Question buildQuestion(SavedWord w) {
        String plain = plain(w.en);
        boolean hasPhoto = w.imagePath != null && new File(w.imagePath).exists();
        String sentence = blankSentence(w);

        // Chỉ đưa vào các dạng mà từ này làm được
        List<Integer> types = new ArrayList<>(Arrays.asList(
                T_WORD_TO_MEANING, T_LISTEN_TO_WORD, T_MEANING_TO_WORD, T_TRUE_FALSE,
                T_TYPE_FROM_MEANING, T_TYPE_FROM_AUDIO));
        if (hasPhoto) {
            types.add(T_PHOTO_TO_WORD);
            types.add(T_TYPE_FROM_PHOTO);
        }
        if (sentence != null) types.add(T_FILL_SENTENCE);
        if (countLetters(plain) >= 3) types.add(T_MISSING_LETTERS);
        if (SINGLE_WORD.matcher(plain).matches()) types.add(T_UNSCRAMBLE);

        Question q = new Question();
        q.word = w;
        q.type = types.get(random.nextInt(types.size()));
        populate(q, sentence);

        // Không đủ đáp án gây nhiễu (kho từ không đọc được, sổ chỉ có 1 từ): chuyển sang dạng gõ từ
        if (isChoice(q.type) && q.options.size() < 2) {
            q.type = T_TYPE_FROM_MEANING;
            q.options.clear();
            populate(q, sentence);
        }
        return q;
    }

    private void populate(Question q, String sentence) {
        String plain = plain(q.word.en);
        switch (q.type) {
            case T_TRUE_FALSE:
                buildTrueFalse(q);
                break;
            case T_FILL_SENTENCE:
                q.sentence = sentence;
                buildChoices(q, false);
                break;
            case T_TYPE_FROM_MEANING:
            case T_TYPE_FROM_PHOTO:
            case T_TYPE_FROM_AUDIO:
                q.pattern = mask(plain, lettersOf(plain));      // chỉ cho biết số chữ cái
                break;
            case T_MISSING_LETTERS:
                q.pattern = missingPattern(plain);
                break;
            case T_UNSCRAMBLE:
                q.scrambled = scramble(plain);
                break;
            default: // T_PHOTO_TO_WORD, T_WORD_TO_MEANING, T_LISTEN_TO_WORD, T_MEANING_TO_WORD
                buildChoices(q, q.type == T_WORD_TO_MEANING);
                break;
        }
    }

    /** 4 đáp án: đáp án đúng là nghĩa tiếng Việt (answerIsMeaning) hoặc từ tiếng Anh. */
    private void buildChoices(Question q, boolean answerIsMeaning) {
        SavedWord w = q.word;
        String correct = answerIsMeaning ? w.vi : w.en;
        q.options.add(correct);
        Set<String> used = new HashSet<>();
        used.add(optKey(correct, answerIsMeaning));

        // Đáp án gây nhiễu: ưu tiên từ khác trong sổ, rồi từ đời thường (COCO), cuối cùng từ ImageNet
        List<SavedWord> others = new ArrayList<>(st.saved);
        others.remove(w);
        Collections.shuffle(others, random);
        for (SavedWord o : others) {
            if (q.options.size() >= OPTIONS) break;
            addOption(q, used, answerIsMeaning ? o.vi : o.en, answerIsMeaning);
        }
        fillFromPool(q, used, st.commonPool, answerIsMeaning);
        fillFromPool(q, used, st.widePool, answerIsMeaning);

        Collections.shuffle(q.options, random);
        q.correctIndex = q.options.indexOf(correct);
    }

    /** Đúng/Sai: một nửa số câu đưa nghĩa đúng, một nửa đưa nghĩa của từ khác. */
    private void buildTrueFalse(Question q) {
        SavedWord w = q.word;
        String wrong = random.nextBoolean() ? pickWrongMeaning(w) : null;
        boolean truth = wrong == null;
        q.claim = truth ? w.vi : wrong;
        q.options.add(getString(R.string.quiz_true));
        q.options.add(getString(R.string.quiz_false));
        q.correctIndex = truth ? 0 : 1;
    }

    private String pickWrongMeaning(SavedWord w) {
        List<String> cands = new ArrayList<>();
        for (SavedWord o : st.saved) if (o.id != w.id) cands.add(o.vi);
        Collections.shuffle(cands, random);
        List<String> poolMeanings = new ArrayList<>();
        for (String[] p : st.commonPool) poolMeanings.add(p[1]);
        for (String[] p : st.widePool) poolMeanings.add(p[1]);
        Collections.shuffle(poolMeanings, random);
        cands.addAll(poolMeanings);
        for (String c : cands) {
            if (c != null && !c.isEmpty() && !c.equalsIgnoreCase(w.vi)) return c;
        }
        return null;
    }

    private void fillFromPool(Question q, Set<String> used, List<String[]> pool, boolean meaning) {
        if (q.options.size() >= OPTIONS || pool.isEmpty()) return;
        List<String[]> copy = new ArrayList<>(pool);
        Collections.shuffle(copy, random);
        for (String[] p : copy) {
            if (q.options.size() >= OPTIONS) break;
            addOption(q, used, meaning ? p[1] : p[0], meaning);
        }
    }

    private void addOption(Question q, Set<String> used, String text, boolean meaning) {
        if (text == null || text.trim().isEmpty()) return;
        if (used.add(optKey(text, meaning))) q.options.add(text);
    }

    // ------------------------------------------------------------------ Tiện ích chữ

    /** "kite (bird)" -> "kite": bỏ phần chú thích trong ngoặc, dùng để hiển thị mẫu và đọc. */
    private static String plain(String en) {
        if (en == null) return "";
        String s = en.replaceAll("\\s*\\(.*?\\)", " ").replaceAll("\\s+", " ").trim();
        return s.isEmpty() ? en.trim() : s;
    }

    /** Chuỗi để TTS đọc (không đọc phần trong ngoặc). */
    private static String spoken(String en) {
        return plain(en);
    }

    /**
     * Dạng so sánh đáp án tiếng Anh: bỏ chú thích trong ngoặc, bỏ dấu (consommé = consomme),
     * bỏ khoảng trắng và dấu câu (band-aid = band aid = bandaid), không phân biệt hoa thường.
     */
    private static String looseKey(String s) {
        String t = Normalizer.normalize(plain(s), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Khóa chống trùng giữa các đáp án: tiếng Việt giữ nguyên dấu, tiếng Anh dùng looseKey. */
    private static String optKey(String text, boolean meaning) {
        return meaning ? text.trim().toLowerCase(Locale.ROOT) : looseKey(text);
    }

    /** Câu ví dụ với từ cần học bị thay bằng chỗ trống; null nếu không có câu hoặc câu không chứa từ. */
    private String blankSentence(SavedWord w) {
        String word = plain(w.en);
        if (w.example == null || w.example.trim().isEmpty() || word.isEmpty()) {
            return null;
        }
        Matcher m = Pattern.compile("(?i)\\b" + Pattern.quote(word) + "\\b").matcher(w.example);
        if (!m.find()) return null;
        return m.replaceAll("_____");
    }

    private static int countLetters(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) n++;
        return n;
    }

    private static Set<Integer> lettersOf(String s) {
        Set<Integer> set = new HashSet<>();
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) set.add(i);
        return set;
    }

    /** Thay các vị trí trong hidden bằng "_", các ký tự cách nhau một khoảng trắng. */
    private static String mask(String s, Set<Integer> hidden) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(hidden.contains(i) ? "_" : String.valueOf(s.charAt(i)));
        }
        return sb.toString();
    }

    /** Che khoảng một nửa số chữ cái (luôn giữ lại ít nhất một chữ). */
    private String missingPattern(String en) {
        List<Integer> pos = new ArrayList<>(lettersOf(en));
        Collections.shuffle(pos, random);
        int hide = Math.max(1, Math.min(pos.size() - 1, Math.round(pos.size() * 0.5f)));
        return mask(en, new HashSet<>(pos.subList(0, hide)));
    }

    /** Xáo trộn chữ cái, cố gắng không trùng với từ gốc. */
    private String scramble(String en) {
        char[] c = en.toLowerCase(Locale.ROOT).toCharArray();
        String original = new String(c);
        String result = original;
        for (int tries = 0; tries < 10 && result.equals(original); tries++) {
            for (int i = c.length - 1; i > 0; i--) {
                int j = random.nextInt(i + 1);
                char t = c[i];
                c[i] = c[j];
                c[j] = t;
            }
            result = new String(c);
        }
        return result;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void setBigText(String text) {
        tvWordBig.setText(text);
        tvWordBig.setTextSize(TypedValue.COMPLEX_UNIT_SP, text.length() > 14 ? 26 : 40);
        tvWordBig.setVisibility(View.VISIBLE);
    }

    private void showPhoto(Question q) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        Bitmap bmp = BitmapFactory.decodeFile(q.word.imagePath, o);
        if (bmp == null) {
            // ảnh hỏng: không để câu hỏi trống, gợi ý bằng nghĩa tiếng Việt
            ivPhoto.setVisibility(View.GONE);
            tvPhonetic.setText(getString(R.string.quiz_meaning_prefix, q.word.vi));
            tvPhonetic.setVisibility(View.VISIBLE);
            return;
        }
        ivPhoto.setImageBitmap(bmp);
        ivPhoto.setVisibility(View.VISIBLE);
    }

    private void hideKeyboard() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(etAnswer.getWindowToken(), 0);
    }

    /**
     * Máy không có giọng đọc tiếng Anh thì các dạng chỉ dựa vào âm thanh không làm được:
     * đổi sang dạng tương đương không cần nghe (đáp án vẫn là từ tiếng Anh).
     */
    private void adaptForNoTts(Question q) {
        if (!speaker.isUnavailable()) return;
        if (q.type == T_LISTEN_TO_WORD) {
            q.type = T_MEANING_TO_WORD;
        } else if (q.type == T_TYPE_FROM_AUDIO) {
            q.type = T_TYPE_FROM_MEANING;
        } else {
            return;
        }
        if (!st.ttsToastShown) {
            st.ttsToastShown = true;
            Toast.makeText(this, R.string.msg_no_tts, Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------------ Hiển thị

    /** @param restoring true khi vẽ lại câu đang làm dở (sau khi xoay màn hình). */
    private void showQuestion(boolean restoring) {
        Question q = st.questions.get(st.current);
        adaptForNoTts(q);

        ui.removeCallbacksAndMessages(null); // hủy lượt tự đọc của câu trước
        layoutEmpty.setVisibility(View.GONE);
        groupResult.setVisibility(View.GONE);
        groupQuiz.setVisibility(View.VISIBLE);
        tvProgress.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.VISIBLE);
        progressBar.setMax(st.questions.size());
        tvProgress.setText(getString(R.string.quiz_progress, st.current + 1, st.questions.size(), st.score));
        progressBar.setProgressCompat(st.current, !restoring);
        tvFeedback.setVisibility(View.GONE);
        btnNext.setVisibility(View.GONE);
        hideKeyboard();

        boolean choice = isChoice(q.type);
        for (int i = 0; i < optionButtons.length; i++) {
            MaterialButton b = optionButtons[i];
            if (choice && i < q.options.size()) {
                b.setText(q.options.get(i));
                b.setVisibility(View.VISIBLE);
            } else {
                b.setVisibility(View.GONE);
            }
            b.setEnabled(true);
            b.setBackgroundTintList(defaultTint);
            b.setTextColor(defaultTextColor);
            b.setStrokeColor(defaultStroke);
        }

        ivPhoto.setVisibility(View.GONE);
        tvWordBig.setVisibility(View.GONE);
        tvPhonetic.setVisibility(View.GONE);
        btnListen.setVisibility(View.GONE);
        groupType.setVisibility(View.GONE);
        groupScramble.setVisibility(View.GONE);
        btnCheck.setVisibility(View.GONE);

        SavedWord w = q.word;
        boolean speakNow = !restoring && !st.answered;
        switch (q.type) {
            case T_PHOTO_TO_WORD:
                tvQuestion.setText(R.string.quiz_q_photo);
                showPhoto(q);
                break;
            case T_WORD_TO_MEANING:
                tvQuestion.setText(R.string.quiz_q_meaning);
                setBigText(w.en);
                if (w.phonetic != null && !w.phonetic.isEmpty()) {
                    tvPhonetic.setText(w.phonetic);
                    tvPhonetic.setVisibility(View.VISIBLE);
                }
                btnListen.setVisibility(View.VISIBLE);
                break;
            case T_LISTEN_TO_WORD:
                tvQuestion.setText(R.string.quiz_q_listen);
                btnListen.setVisibility(View.VISIBLE);
                if (speakNow) autoSpeak(w.en);
                break;
            case T_MEANING_TO_WORD:
                tvQuestion.setText(R.string.quiz_q_meaning_to_word);
                setBigText(w.vi);
                break;
            case T_FILL_SENTENCE:
                tvQuestion.setText(R.string.quiz_q_fill);
                tvPhonetic.setText(q.sentence + "\n(" + w.vi + ")");
                tvPhonetic.setVisibility(View.VISIBLE);
                break;
            case T_TRUE_FALSE:
                tvQuestion.setText(getString(R.string.quiz_q_tf, q.claim));
                setBigText(w.en);
                btnListen.setVisibility(View.VISIBLE);
                break;
            case T_TYPE_FROM_MEANING:
                tvQuestion.setText(R.string.quiz_q_type_meaning);
                setBigText(w.vi);
                showPattern(q);
                setupTyping(restoring);
                break;
            case T_TYPE_FROM_PHOTO:
                tvQuestion.setText(R.string.quiz_q_type_photo);
                showPhoto(q);
                showPattern(q);
                setupTyping(restoring);
                break;
            case T_TYPE_FROM_AUDIO:
                tvQuestion.setText(R.string.quiz_q_type_audio);
                btnListen.setVisibility(View.VISIBLE);
                if (speakNow) autoSpeak(w.en);
                setupTyping(restoring);
                break;
            case T_MISSING_LETTERS:
                tvQuestion.setText(R.string.quiz_q_missing);
                setBigText(q.pattern);
                tvPhonetic.setText(getString(R.string.quiz_meaning_prefix, w.vi));
                tvPhonetic.setVisibility(View.VISIBLE);
                setupTyping(restoring);
                break;
            default: // T_UNSCRAMBLE
                tvQuestion.setText(R.string.quiz_q_scramble);
                tvPhonetic.setText(getString(R.string.quiz_meaning_prefix, w.vi));
                tvPhonetic.setVisibility(View.VISIBLE);
                setupScramble(q, restoring);
                break;
        }

        if (st.answered) restoreAnswered(q);
    }

    /** Dựng lại giao diện của câu đã trả lời (sau khi xoay màn hình). Không cộng điểm, không đọc lại. */
    private void restoreAnswered(Question q) {
        if (isChoice(q.type)) {
            for (MaterialButton b : optionButtons) b.setEnabled(false);
            if (q.correctIndex >= 0 && q.correctIndex < optionButtons.length) {
                paint(optionButtons[q.correctIndex], GREEN);
            }
            if (!st.lastCorrect && st.chosenIndex >= 0 && st.chosenIndex < optionButtons.length) {
                paint(optionButtons[st.chosenIndex], RED);
            }
        } else {
            etAnswer.setEnabled(false);
            btnCheck.setVisibility(View.GONE);
            btnUndo.setEnabled(false);
            btnClearAll.setEnabled(false);
            for (MaterialButton b : letterButtons) b.setEnabled(false);
        }
        applyFeedback(q, st.lastCorrect, st.lastCorrectText, false);
    }

    /** Tự đọc 1 lần khi hiện câu hỏi; nếu TTS còn đang khởi tạo thì thử lại một lần. */
    private void autoSpeak(String word) {
        final String text = spoken(word);
        ui.postDelayed(() -> {
            if (!speaker.speak(text) && !speaker.isUnavailable()) {
                ui.postDelayed(() -> speaker.speak(text), 900);
            }
        }, 600);
    }

    private void showPattern(Question q) {
        tvPhonetic.setText(q.pattern);
        tvPhonetic.setVisibility(View.VISIBLE);
    }

    private void setupTyping(boolean restoring) {
        groupType.setVisibility(View.VISIBLE);
        // khi xoay màn hình, hệ thống tự khôi phục chữ đang gõ nên không xóa
        if (!restoring) etAnswer.setText("");
        etAnswer.setEnabled(true);
        btnCheck.setEnabled(true);
        btnCheck.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ Sắp xếp chữ cái

    private void setupScramble(Question q, boolean restoring) {
        groupScramble.setVisibility(View.VISIBLE);
        built.setLength(0);
        letterButtons.clear();
        glLetters.removeAllViews();
        if (!restoring) st.usedLetters.clear();

        for (int i = 0; i < q.scrambled.length(); i++) {
            final int index = i;
            final char ch = q.scrambled.charAt(i);
            MaterialButton b = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setText(String.valueOf(ch).toUpperCase(Locale.ROOT));
            b.setAllCaps(false);
            b.setTextSize(20);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setMinHeight(dp(56));
            b.setPadding(0, 0, 0, 0);
            b.setOnClickListener(v -> {
                if (st.answered) return;
                built.append(ch);
                st.usedLetters.add(index);
                b.setEnabled(false);
                refreshBuilt(q);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            glLetters.addView(b, lp);
            letterButtons.add(b);
        }

        // Dựng lại các chữ đã xếp dở
        for (int idx : st.usedLetters) {
            if (idx >= 0 && idx < letterButtons.size()) {
                built.append(q.scrambled.charAt(idx));
                letterButtons.get(idx).setEnabled(false);
            }
        }

        btnUndo.setEnabled(true);
        btnClearAll.setEnabled(true);
        btnCheck.setVisibility(View.VISIBLE);
        refreshBuilt(q);
    }

    private void refreshBuilt(Question q) {
        int n = q.scrambled.length();
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < n; k++) {
            if (k > 0) sb.append(' ');
            sb.append(k < built.length() ? String.valueOf(built.charAt(k)).toUpperCase(Locale.ROOT) : "_");
        }
        tvBuilt.setText(sb.toString());
        btnCheck.setEnabled(built.length() == n);
    }

    private void undoLetter() {
        if (st.answered || st.usedLetters.isEmpty() || st.current >= st.questions.size()) return;
        int last = st.usedLetters.remove(st.usedLetters.size() - 1);
        if (built.length() > 0) built.deleteCharAt(built.length() - 1);
        if (last >= 0 && last < letterButtons.size()) letterButtons.get(last).setEnabled(true);
        refreshBuilt(st.questions.get(st.current));
    }

    // ------------------------------------------------------------------ Chấm điểm

    /** Trả lời bằng cách chọn đáp án (các dạng trắc nghiệm). */
    private void onAnswer(int chosen) {
        if (st.answered || st.current >= st.questions.size()) return;
        Question q = st.questions.get(st.current);
        if (chosen < 0 || chosen >= q.options.size()) return;
        st.answered = true;
        st.chosenIndex = chosen;
        boolean correct = chosen == q.correctIndex;

        for (MaterialButton b : optionButtons) b.setEnabled(false);
        paint(optionButtons[q.correctIndex], GREEN);
        if (!correct) paint(optionButtons[chosen], RED);

        finishQuestion(q, correct, q.options.get(q.correctIndex));
    }

    /** Trả lời bằng cách gõ hoặc xếp chữ (dạng gõ từ và dạng sắp xếp). */
    private void submitText(String text) {
        String given = looseKey(text);
        if (given.isEmpty()) return;
        Question q = st.questions.get(st.current);
        st.answered = true;
        // so sánh "lỏng": bỏ ngoặc, dấu, khoảng trắng, dấu câu, hoa/thường
        boolean correct = given.equals(looseKey(q.word.en));

        etAnswer.setEnabled(false);
        btnCheck.setVisibility(View.GONE);
        btnUndo.setEnabled(false);
        btnClearAll.setEnabled(false);
        for (MaterialButton b : letterButtons) b.setEnabled(false);
        hideKeyboard();

        finishQuestion(q, correct, q.word.en);
    }

    private void finishQuestion(Question q, boolean correct, String correctText) {
        if (correct) st.score++;
        st.lastCorrect = correct;
        st.lastCorrectText = correctText;
        Prefs.markStudyDay(this); // tính vào chuỗi ngày học ở màn Thống kê
        recordReview(q.word, correct);
        applyFeedback(q, correct, correctText, true);
    }

    /** Ghi kết quả vào bậc ghi nhớ của từ (lưu máy và đồng bộ đám mây) để lần sau hỏi đúng lúc. */
    private void recordReview(SavedWord w, boolean correct) {
        Review.apply(w, correct, System.currentTimeMillis());
        final Context app = getApplicationContext();
        AppDatabase.IO.execute(() -> {
            try {
                AppDatabase.get(app).savedWordDao().updateReview(w.id, w.box, w.dueAt, w.wrongCount);
                CloudSync.pushReview(w);
            } catch (Exception ignored) {
                // lỗi lưu không được làm hỏng bài đang làm
            }
        });
    }

    private void applyFeedback(Question q, boolean correct, String correctText, boolean speak) {
        SavedWord w = q.word;
        String detail = w.en + (w.phonetic != null && !w.phonetic.isEmpty() ? "  " + w.phonetic : "") + "  -  " + w.vi;
        String head = correct ? getString(R.string.quiz_correct)
                : getString(R.string.quiz_wrong, correctText);

        // Dòng đầu in đậm, tô xanh nếu đúng, đỏ nếu sai; dòng sau là thông tin từ
        SpannableString fb = new SpannableString(head + "\n" + detail);
        fb.setSpan(new StyleSpan(Typeface.BOLD), 0, head.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        fb.setSpan(new ForegroundColorSpan(correct ? GREEN : RED), 0, head.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tvFeedback.setText(fb);
        tvFeedback.setVisibility(View.VISIBLE);

        tvProgress.setText(getString(R.string.quiz_progress, st.current + 1, st.questions.size(), st.score));
        progressBar.setProgressCompat(st.current + 1, speak);
        btnNext.setText(st.current + 1 >= st.questions.size() ? R.string.quiz_finish : R.string.quiz_next);
        btnNext.setVisibility(View.VISIBLE);
        if (speak) speaker.speak(spoken(w.en)); // đọc lại từ đúng để nhớ phát âm
    }

    private void nextQuestion() {
        st.current++;
        resetQuestionState();
        if (st.current >= st.questions.size()) {
            st.finished = true;
            showResult();
        } else {
            showQuestion(false);
        }
    }

    private void paint(MaterialButton b, int color) {
        b.setBackgroundTintList(ColorStateList.valueOf(color));
        b.setStrokeColor(ColorStateList.valueOf(color));
        b.setTextColor(Color.WHITE);
    }

    private void showResult() {
        ui.removeCallbacksAndMessages(null);
        groupQuiz.setVisibility(View.GONE);
        groupResult.setVisibility(View.VISIBLE);
        layoutEmpty.setVisibility(View.GONE);
        tvProgress.setVisibility(View.GONE);
        progressBar.setVisibility(View.GONE);
        int total = st.questions.size();
        tvScore.setText(getString(R.string.quiz_score, st.score, total));
        double ratio = total == 0 ? 0 : (double) st.score / total;
        tvEmoji.setText(ratio >= 0.8 ? "🏆" : ratio >= 0.5 ? "👍" : "💪");
        String msg = getString(ratio >= 0.8 ? R.string.quiz_msg_great
                : ratio >= 0.5 ? R.string.quiz_msg_good : R.string.quiz_msg_try);
        int wrong = total - st.score;
        if (wrong > 0) msg += "\n" + getString(R.string.quiz_review_note, wrong);
        tvResultMsg.setText(msg);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacksAndMessages(null); // không tự đọc khi màn hình không còn hiển thị
    }

    @Override
    protected void onDestroy() {
        if (st != null && st.onLoaded == loadedListener) st.onLoaded = null;
        ui.removeCallbacksAndMessages(null);
        if (isFinishing()) speaker.stop();
        super.onDestroy();
    }
}
