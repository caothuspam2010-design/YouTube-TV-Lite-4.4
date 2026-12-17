package com.youtubetv.lite44.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.youtubetv.lite44.R;
import com.youtubetv.lite44.adapter.VideoGridAdapter;
import com.youtubetv.lite44.model.VideoItem;
import com.youtubetv.lite44.network.YouTubeApi;
import com.youtubetv.lite44.util.DeviceUtils;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class SearchActivity extends AppCompatActivity implements VideoGridAdapter.OnVideoClickListener {

    private static final String PREFS_NAME = "youtube_tv_lite_prefs";
    private static final String KEY_RECENT_SEARCHES = "pref_recent_searches";
    private static final String KEY_RECENT_SEARCHES_ORDERED = "pref_recent_searches_ordered_v2";
    private static final int MAX_RECENT_SEARCHES = 12;
    private static final int REQ_VOICE_SEARCH = 2044;

    private EditText etSearchQuery;
    private Button btnDoSearch;
    private Button btnVoiceSearch;
    private Button btnClearSearch;
    private Button btnBack;
    private View layoutVirtualKeyboard;
    private LinearLayout layoutSuggestions;
    private RecyclerView rvSearchResults;
    private View layoutSearchLoading;
    private TextView tvEmptySearch;

    private VideoGridAdapter videoGridAdapter;
    private int searchToken = 0;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<String> liveAutocompleteSuggestions = new ArrayList<>();
    private final Runnable autocompleteDebounceRunnable = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed() || etSearchQuery == null) return;
            final String q = etSearchQuery.getText().toString().trim();
            if (q.length() < 2) {
                liveAutocompleteSuggestions.clear();
                setupSuggestions();
                return;
            }
            YouTubeApi.getInstance().getSearchSuggestions(q, new YouTubeApi.ApiCallback<List<String>>() {
                @Override
                public void onSuccess(List<String> result) {
                    if (isFinishing() || isDestroyed()) return;
                    liveAutocompleteSuggestions.clear();
                    if (result != null) {
                        liveAutocompleteSuggestions.addAll(result);
                    }
                    setupSuggestions();
                }

                @Override
                public void onError(String error) {
                }
            });
        }
    };

    private final List<String> defaultSuggestions = Arrays.asList(
            "🔥 Xu hướng " + Calendar.getInstance().get(Calendar.YEAR),
            "🎵 Nhạc trẻ remix",
            "🎤 Karaoke chọn lọc",
            "📻 Nhạc vàng bolero",
            "😂 Hài kịch vui nhộn",
            "📰 Tin tức thời sự 24h",
            "⚽ Bóng đá hôm nay",
            "👶 Hoạt hình thiếu nhi",
            "🎬 Phim ngắn hay nhất");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (DeviceUtils.isTv(this)) {
            // Suppress system soft keyboard from covering TV screen
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        setContentView(R.layout.activity_search);

        initViews();
        setupVirtualKeyboard();
        setupSuggestions();
        setupRecyclerView();
        applyAdaptiveLayout();

        if (DeviceUtils.isTv(this)) {
            // Default TV Focus on 'A' key for quick D-Pad remote typing
            View firstKey = findViewById(R.id.key_A);
            if (firstKey != null) {
                firstKey.requestFocus();
            }
        } else if (etSearchQuery != null) {
            // Phone/touch: focus input & open soft keyboard immediately
            etSearchQuery.requestFocus();
            etSearchQuery.postDelayed(() -> {
                if (isFinishing() || isDestroyed()) return;
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(etSearchQuery, InputMethodManager.SHOW_IMPLICIT);
                }
            }, 180);
        }
    }

    private void initViews() {
        etSearchQuery = findViewById(R.id.etSearchQuery);
        btnDoSearch = findViewById(R.id.btnDoSearch);
        btnVoiceSearch = findViewById(R.id.btnVoiceSearch);
        btnClearSearch = findViewById(R.id.btnClearSearch);
        btnBack = findViewById(R.id.btnBack);
        layoutVirtualKeyboard = findViewById(R.id.layoutVirtualKeyboard);
        layoutSuggestions = findViewById(R.id.layoutSuggestions);
        rvSearchResults = findViewById(R.id.rvSearchResults);
        layoutSearchLoading = findViewById(R.id.layoutSearchLoading);
        tvEmptySearch = findViewById(R.id.tvEmptySearch);

        btnBack.setOnClickListener(v -> finish());
        btnDoSearch.setOnClickListener(v -> performSearch());

        if (btnVoiceSearch != null) {
            Intent probe = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            if (probe.resolveActivity(getPackageManager()) != null) {
                btnVoiceSearch.setVisibility(View.VISIBLE);
                btnVoiceSearch.setOnClickListener(v -> startVoiceSearch());
                setupFocusAnimation(btnVoiceSearch);
            } else {
                btnVoiceSearch.setVisibility(View.GONE);
            }
        }

        etSearchQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                mainHandler.removeCallbacks(autocompleteDebounceRunnable);
                if (s == null || s.toString().trim().length() < 2) {
                    if (!liveAutocompleteSuggestions.isEmpty()) {
                        liveAutocompleteSuggestions.clear();
                        setupSuggestions();
                    }
                    return;
                }
                mainHandler.postDelayed(autocompleteDebounceRunnable, 260L);
            }
        });
        if (btnClearSearch != null) {
            btnClearSearch.setOnClickListener(v -> {
                etSearchQuery.setText("");
                if (DeviceUtils.isTv(SearchActivity.this)) {
                    View firstKey = findViewById(R.id.key_A);
                    if (firstKey != null) {
                        firstKey.requestFocus();
                        return;
                    }
                }
                etSearchQuery.requestFocus();
            });
            setupFocusAnimation(btnClearSearch);
        }

        setupFocusAnimation(btnBack);
        setupFocusAnimation(btnDoSearch);

        // Hide soft keyboard on TV if search input gets focused
        etSearchQuery.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                if (DeviceUtils.isTv(SearchActivity.this)) {
                    hideSoftKeyboard();
                }
                v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(100).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(100).start();
            }
        });

        if (DeviceUtils.isTv(this)) {
            etSearchQuery.setNextFocusDownId(R.id.key_A);
        }

        etSearchQuery.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                            && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                performSearch();
                return true;
            }
            return false;
        });
    }

    /**
     * Set up On-Screen Leanback Virtual Keyboard for TV Remote D-Pad Navigation
     */
    private void setupVirtualKeyboard() {
        int[] letterKeyIds = {
                R.id.key_A, R.id.key_B, R.id.key_C, R.id.key_D, R.id.key_E, R.id.key_F,
                R.id.key_G, R.id.key_H, R.id.key_I, R.id.key_J, R.id.key_K, R.id.key_L,
                R.id.key_M, R.id.key_N, R.id.key_O, R.id.key_P, R.id.key_Q, R.id.key_R,
                R.id.key_S, R.id.key_T, R.id.key_U, R.id.key_V, R.id.key_W, R.id.key_X,
                R.id.key_Y, R.id.key_Z, R.id.key_1, R.id.key_2, R.id.key_3, R.id.key_4,
                R.id.key_5, R.id.key_6, R.id.key_7, R.id.key_8, R.id.key_9, R.id.key_0,
                R.id.key_AW, R.id.key_AA, R.id.key_DD, R.id.key_EE, R.id.key_OO, R.id.key_OW, R.id.key_UW
        };

        for (int id : letterKeyIds) {
            TextView keyView = findViewById(id);
            if (keyView != null) {
                final String charText = keyView.getText().toString();
                keyView.setOnClickListener(v -> appendQuery(charText));
                setupTvKeyFocus(keyView);
            }
        }

        // Action Keys
        TextView keySpace = findViewById(R.id.key_space);
        if (keySpace != null) {
            keySpace.setOnClickListener(v -> appendQuery(" "));
            setupTvKeyFocus(keySpace);
        }

        TextView keyBackspace = findViewById(R.id.key_backspace);
        if (keyBackspace != null) {
            keyBackspace.setOnClickListener(v -> deleteLastChar());
            setupTvKeyFocus(keyBackspace);
        }

        TextView keyClear = findViewById(R.id.key_clear);
        if (keyClear != null) {
            keyClear.setOnClickListener(v -> {
                etSearchQuery.setText("");
                View firstKey = findViewById(R.id.key_A);
                if (firstKey != null)
                    firstKey.requestFocus();
            });
            setupTvKeyFocus(keyClear);
        }

        TextView keySearch = findViewById(R.id.key_search);
        if (keySearch != null) {
            keySearch.setOnClickListener(v -> performSearch());
            setupFocusAnimation(keySearch);
        }

        // Right-most keys navigation flow to search results/suggestions
        int[] rightmostKeyIds = {
                R.id.key_F, R.id.key_L, R.id.key_R, R.id.key_X, R.id.key_4, R.id.key_0, R.id.key_UW, R.id.key_search
        };
        View.OnKeyListener keyRightListener = (v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (rvSearchResults.getVisibility() == View.VISIBLE && rvSearchResults.getChildCount() > 0) {
                    View first = rvSearchResults.getChildAt(0);
                    if (first != null) {
                        first.requestFocus();
                        return true;
                    }
                } else if (layoutSuggestions != null && layoutSuggestions.getChildCount() > 0) {
                    View first = layoutSuggestions.getChildAt(0);
                    if (first != null) {
                        first.requestFocus();
                        return true;
                    }
                }
            }
            return false;
        };
        for (int id : rightmostKeyIds) {
            View view = findViewById(id);
            if (view != null) {
                view.setNextFocusRightId(R.id.rvSearchResults);
                view.setOnKeyListener(keyRightListener);
            }
        }

        // Top row navigation flow up to search bar
        int[] topRowKeyIds = {
                R.id.key_A, R.id.key_B, R.id.key_C, R.id.key_D, R.id.key_E, R.id.key_F
        };
        for (int id : topRowKeyIds) {
            View view = findViewById(id);
            if (view != null) {
                view.setNextFocusUpId(R.id.etSearchQuery);
            }
        }
    }

    private void appendQuery(String text) {
        if (text == null) return;
        int start = etSearchQuery.getSelectionStart();
        int end = etSearchQuery.getSelectionEnd();
        if (start >= 0 && end >= 0) {
            int lo = Math.min(start, end);
            int hi = Math.max(start, end);
            etSearchQuery.getText().replace(lo, hi, text);
            etSearchQuery.setSelection(Math.min(lo + text.length(), etSearchQuery.getText().length()));
        } else {
            etSearchQuery.append(text);
            etSearchQuery.setSelection(etSearchQuery.getText().length());
        }
    }

    private void deleteLastChar() {
        int len = etSearchQuery.getText().length();
        if (len <= 0) return;
        int start = etSearchQuery.getSelectionStart();
        int end = etSearchQuery.getSelectionEnd();
        if (start >= 0 && end >= 0 && start != end) {
            int lo = Math.min(start, end);
            int hi = Math.max(start, end);
            etSearchQuery.getText().delete(lo, hi);
            etSearchQuery.setSelection(Math.min(lo, etSearchQuery.getText().length()));
        } else if (start > 0 && start <= len) {
            etSearchQuery.getText().delete(start - 1, start);
            etSearchQuery.setSelection(Math.min(start - 1, etSearchQuery.getText().length()));
        } else {
            etSearchQuery.getText().delete(len - 1, len);
            etSearchQuery.setSelection(etSearchQuery.getText().length());
        }
    }

    private void setupTvKeyFocus(TextView keyView) {
        if (keyView == null)
            return;
        keyView.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                keyView.setTextColor(0xFF0F0F0F); // High contrast dark text on white focus background
                v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(100).start();
            } else {
                keyView.setTextColor(0xFFFFFFFF); // White text on dark key
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(100).start();
            }
        });
    }

    private void hideSoftKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && etSearchQuery != null) {
            imm.hideSoftInputFromWindow(etSearchQuery.getWindowToken(), 0);
        }
    }

    private void setupFocusAnimation(View view) {
        if (view == null)
            return;
        view.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(120).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();
            }
        });
    }

    private void startVoiceSearch() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói từ khóa tìm kiếm YouTube...");
            startActivityForResult(intent, REQ_VOICE_SEARCH);
        } catch (Throwable t) {
            Toast.makeText(this, "Thiết bị không hỗ trợ tìm kiếm bằng giọng nói", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VOICE_SEARCH && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty() && matches.get(0) != null && !matches.get(0).trim().isEmpty()) {
                String spoken = matches.get(0).trim();
                etSearchQuery.setText(spoken);
                etSearchQuery.setSelection(spoken.length());
                performSearch();
            }
        }
    }

    private void setupSuggestions() {
        layoutSuggestions.removeAllViews();

        // 0. Live YouTube Autocomplete suggestions when typing
        if (!liveAutocompleteSuggestions.isEmpty()) {
            for (final String suggestion : liveAutocompleteSuggestions) {
                addSuggestionChip("🔍 " + suggestion, suggestion, false);
            }
            return;
        }

        // 1. Load ordered recent searches (newest first)
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        List<String> recentList = loadOrderedRecentSearches(prefs);
        if (!recentList.isEmpty()) {
            for (final String query : recentList) {
                addSuggestionChip("🕒 " + query, query, true);
            }
            addClearRecentChip();
        }

        // 2. Load popular default suggestions
        for (final String s : defaultSuggestions) {
            String cleanQuery = s.replaceAll("^[🔥🎵🎤📻😂📰⚽👶🎬]\\s*", "");
            addSuggestionChip(s, cleanQuery, false);
        }
    }

    private void addClearRecentChip() {
        TextView chip = new TextView(this);
        chip.setText("🗑️ Xóa lịch sử tìm");
        chip.setTextColor(0xFFFF6B6B);
        chip.setTextSize(12);
        chip.setBackgroundResource(R.drawable.bg_category_chip);
        chip.setPadding(dpToPx(12), dpToPx(7), dpToPx(12), dpToPx(7));
        chip.setFocusable(true);
        chip.setClickable(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, dpToPx(8), 0);
        chip.setLayoutParams(params);
        chip.setOnClickListener(v -> {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .remove(KEY_RECENT_SEARCHES_ORDERED)
                    .remove(KEY_RECENT_SEARCHES)
                    .apply();
            setupSuggestions();
            Toast.makeText(this, "Đã xóa lịch sử tìm kiếm", Toast.LENGTH_SHORT).show();
        });
        chip.setOnFocusChangeListener((v, hasFocus) -> {
            chip.setTextColor(hasFocus ? 0xFF0F0F0F : 0xFFFF6B6B);
            v.animate().scaleX(hasFocus ? 1.06f : 1.0f).scaleY(hasFocus ? 1.06f : 1.0f).setDuration(120).start();
        });
        layoutSuggestions.addView(chip);
    }

    private List<String> loadOrderedRecentSearches(SharedPreferences prefs) {
        String rawJson = prefs.getString(KEY_RECENT_SEARCHES_ORDERED, "");
        if (rawJson != null && !rawJson.isEmpty()) {
            return parseRecentSearchesJson(rawJson);
        }
        Set<String> legacy = prefs.getStringSet(KEY_RECENT_SEARCHES, null);
        if (legacy != null && !legacy.isEmpty()) {
            List<String> migrated = new ArrayList<>();
            for (String s : legacy) {
                if (s != null && !s.trim().isEmpty()) {
                    migrated.add(s.trim());
                }
            }
            return migrated;
        }
        return new ArrayList<>();
    }

    /**
     * Pure helper: inserts query at head, removes case-insensitive duplicates, trims to maxSize.
     */
    public static List<String> addRecentSearchOrdered(List<String> existing, String query, int maxSize) {
        List<String> result = new ArrayList<>();
        if (query != null) {
            String trimmed = query.trim();
            if (trimmed.length() >= 2) {
                result.add(trimmed);
            }
        }
        if (existing != null) {
            for (String item : existing) {
                if (item == null) continue;
                String trimmed = item.trim();
                if (trimmed.isEmpty()) continue;
                boolean duplicate = false;
                for (String kept : result) {
                    if (kept.equalsIgnoreCase(trimmed)) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    result.add(trimmed);
                }
                if (maxSize > 0 && result.size() >= maxSize) {
                    break;
                }
            }
        }
        if (maxSize > 0 && result.size() > maxSize) {
            return new ArrayList<>(result.subList(0, maxSize));
        }
        return result;
    }

    public static String serializeRecentSearchesJson(List<String> list) {
        JSONArray arr = new JSONArray();
        if (list != null) {
            for (String s : list) {
                if (s != null && !s.trim().isEmpty()) {
                    arr.put(s.trim());
                }
            }
        }
        return arr.toString();
    }

    public static List<String> parseRecentSearchesJson(String json) {
        List<String> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) {
            return out;
        }
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                String val = arr.optString(i, "").trim();
                if (!val.isEmpty()) {
                    out.add(val);
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void addSuggestionChip(String displayText, String searchQuery, boolean isRecent) {
        TextView chip = new TextView(this);
        chip.setText(displayText);
        chip.setTextColor(getResources().getColor(R.color.text_white));
        chip.setTextSize(13);
        chip.setBackgroundResource(R.drawable.bg_category_chip);
        chip.setPadding(dpToPx(14), dpToPx(7), dpToPx(14), dpToPx(7));
        chip.setFocusable(true);
        chip.setClickable(true);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, dpToPx(8), 0);
        chip.setLayoutParams(params);

        chip.setOnClickListener(v -> {
            etSearchQuery.setText(searchQuery);
            etSearchQuery.setSelection(searchQuery.length());
            performSearch();
        });

        chip.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                chip.setTextColor(0xFF0F0F0F);
                v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120).start();
            } else {
                chip.setTextColor(0xFFFFFFFF);
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();
            }
        });

        layoutSuggestions.addView(chip);
    }

    private void saveRecentSearch(String query) {
        if (query == null || query.trim().length() < 2)
            return;
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            List<String> existing = loadOrderedRecentSearches(prefs);
            List<String> updated = addRecentSearchOrdered(existing, query, MAX_RECENT_SEARCHES);
            prefs.edit()
                    .putString(KEY_RECENT_SEARCHES_ORDERED, serializeRecentSearchesJson(updated))
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private void setupRecyclerView() {
        int spanCount;
        if (DeviceUtils.isPhonePortrait(this)) {
            spanCount = 1;
        } else if (DeviceUtils.isTv(this)) {
            spanCount = 2;
        } else {
            spanCount = DeviceUtils.getOptimalGridSpanCount(this);
        }

        GridLayoutManager gridLayoutManager = new GridLayoutManager(this, spanCount);
        rvSearchResults.setLayoutManager(gridLayoutManager);
        rvSearchResults.setItemViewCacheSize(4);

        rvSearchResults.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                super.onScrollStateChanged(recyclerView, newState);
                try {
                    if (newState == RecyclerView.SCROLL_STATE_DRAGGING
                            || newState == RecyclerView.SCROLL_STATE_SETTLING) {
                        Glide.with(SearchActivity.this).pauseRequests();
                    } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        Glide.with(SearchActivity.this).resumeRequests();
                    }
                } catch (Throwable ignored) {
                }
            }
        });

        videoGridAdapter = new VideoGridAdapter(this);
        videoGridAdapter.setNavigationTargetIds(spanCount, DeviceUtils.isTv(this) ? R.id.key_F : 0,
                R.id.layoutSuggestions);
        rvSearchResults.setAdapter(videoGridAdapter);
    }

    private void applyAdaptiveLayout() {
        boolean isTv = DeviceUtils.isTv(this);
        boolean isPortraitPhone = DeviceUtils.isPhonePortrait(this);
        if (layoutVirtualKeyboard != null) {
            layoutVirtualKeyboard.setVisibility(isTv ? View.VISIBLE : View.GONE);
        }
        if (tvEmptySearch != null && rvSearchResults.getVisibility() != View.VISIBLE
                && layoutSearchLoading.getVisibility() != View.VISIBLE) {
            tvEmptySearch.setText(isTv
                    ? "🔍 Chọn chữ cái trên bàn phím ảo bên trái hoặc bấm gợi ý để tìm video"
                    : "🔍 Nhập từ khóa ở ô trên hoặc chạm gợi ý để tìm kiếm video nhanh chóng");
        }

        if (btnBack != null) {
            btnBack.setText(isPortraitPhone ? "←" : "← Quay lại");
        }
        if (btnClearSearch != null) {
            btnClearSearch.setText(isPortraitPhone ? "✕" : "✕ Xóa");
        }
        if (btnDoSearch != null) {
            btnDoSearch.setText(isPortraitPhone ? "🔍" : "🔍 Tìm kiếm");
        }

        int spanCount;
        if (isPortraitPhone) {
            spanCount = 1;
        } else if (isTv) {
            spanCount = 2;
        } else {
            spanCount = DeviceUtils.getOptimalGridSpanCount(this);
        }

        if (rvSearchResults != null && rvSearchResults.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) rvSearchResults.getLayoutManager()).setSpanCount(spanCount);
        }
        if (videoGridAdapter != null) {
            videoGridAdapter.setNavigationTargetIds(spanCount, isTv ? R.id.key_F : 0, R.id.layoutSuggestions);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyAdaptiveLayout();
    }

    private void performSearch() {
        String query = etSearchQuery.getText().toString().trim();
        if (query.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập từ khóa tìm kiếm", Toast.LENGTH_SHORT).show();
            return;
        }

        hideSoftKeyboard();
        saveRecentSearch(query);
        setupSuggestions();

        final int currentToken = ++searchToken;
        layoutSearchLoading.setVisibility(View.VISIBLE);
        tvEmptySearch.setVisibility(View.GONE);
        rvSearchResults.setVisibility(View.GONE);

        final List<VideoItem> searchResults = new ArrayList<>();
        final Set<String> seenIds = new HashSet<>();

        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_FEED_CALL);
        YouTubeApi.getInstance().searchVideosWithTag(query, YouTubeApi.TAG_FEED_CALL, new YouTubeApi.ApiCallback<List<VideoItem>>() {
            @Override
            public void onSuccess(List<VideoItem> result1) {
                if (isFinishing() || isDestroyed() || currentToken != searchToken) {
                    return;
                }
                if (result1 != null) {
                    for (VideoItem item : result1) {
                        if (item != null && item.getVideoId() != null && seenIds.add(item.getVideoId())) {
                            searchResults.add(item);
                        }
                    }
                }

                // Skip redundant 2nd query when primary already returned enough relevant videos
                if (searchResults.size() >= 8) {
                    layoutSearchLoading.setVisibility(View.GONE);
                    tvEmptySearch.setVisibility(View.GONE);
                    rvSearchResults.setVisibility(View.VISIBLE);
                    videoGridAdapter.setVideos(searchResults);
                    rvSearchResults.requestFocus();
                    return;
                }

                // Fallback 2nd query only if primary returned sparse results
                String query2 = query + " mới nhất";
                YouTubeApi.getInstance().searchVideosWithTag(query2, YouTubeApi.TAG_FEED_CALL, new YouTubeApi.ApiCallback<List<VideoItem>>() {
                    @Override
                    public void onSuccess(List<VideoItem> result2) {
                        if (isFinishing() || isDestroyed() || currentToken != searchToken) {
                            return;
                        }
                        layoutSearchLoading.setVisibility(View.GONE);
                        if (result2 != null) {
                            for (VideoItem item : result2) {
                                if (item != null && item.getVideoId() != null && seenIds.add(item.getVideoId())) {
                                    searchResults.add(item);
                                }
                            }
                        }

                        if (searchResults.isEmpty()) {
                            tvEmptySearch.setVisibility(View.VISIBLE);
                            tvEmptySearch.setText("Không tìm thấy video nào cho: \"" + query + "\"");
                            rvSearchResults.setVisibility(View.GONE);
                        } else {
                            tvEmptySearch.setVisibility(View.GONE);
                            rvSearchResults.setVisibility(View.VISIBLE);
                            videoGridAdapter.setVideos(searchResults);
                            rvSearchResults.requestFocus();
                        }
                    }

                    @Override
                    public void onError(String error) {
                        if (isFinishing() || isDestroyed() || currentToken != searchToken) {
                            return;
                        }
                        layoutSearchLoading.setVisibility(View.GONE);
                        if (!searchResults.isEmpty()) {
                            tvEmptySearch.setVisibility(View.GONE);
                            rvSearchResults.setVisibility(View.VISIBLE);
                            videoGridAdapter.setVideos(searchResults);
                            rvSearchResults.requestFocus();
                        } else {
                            tvEmptySearch.setVisibility(View.VISIBLE);
                            tvEmptySearch.setText("Lỗi tìm kiếm: " + error);
                        }
                    }
                });
            }

            @Override
            public void onError(String error) {
                if (isFinishing() || isDestroyed() || currentToken != searchToken) {
                    return;
                }
                layoutSearchLoading.setVisibility(View.GONE);
                tvEmptySearch.setVisibility(View.VISIBLE);
                tvEmptySearch.setText("Lỗi tìm kiếm: " + error);
            }
        });
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            appendQuery(String.valueOf(keyCode - KeyEvent.KEYCODE_0));
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_DEL) {
            deleteLastChar();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            Glide.with(this).resumeRequests();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            Glide.with(this).pauseRequests();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onVideoClick(VideoItem item) {
        if (item == null)
            return;
        try {
            Glide.with(this).pauseRequests();
            Glide.get(this).clearMemory();
        } catch (Throwable ignored) {
        }
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("video_item", item);
        startActivity(intent);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        try {
            com.bumptech.glide.Glide.get(this).trimMemory(level);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_SUGGEST_CALL);
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_FEED_CALL);
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        try {
            com.bumptech.glide.Glide.get(this).clearMemory();
        } catch (Throwable ignored) {
        }
    }
}
