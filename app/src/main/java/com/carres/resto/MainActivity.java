package com.carres.resto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mes Carrés : des pages de mini-navigateurs entièrement personnalisables.
 * - Plusieurs pages (onglets en haut), chacune avec 1 à 6 carrés.
 * - Chaque carré : nom, couleur, page de départ, barre d'adresse / recherche.
 * - Les connexions et la dernière page de chaque carré sont gardées.
 * - Une page peut avoir son propre raccourci sur l'écran d'accueil.
 */
public class MainActivity extends Activity {

    static final int[] PALETTE = {
            0xFF00E5FF, 0xFFFF2BD6, 0xFF39FF14, 0xFFFFC93C,
            0xFFFF5F1F, 0xFF8B5CFF, 0xFFFF3B5C, 0xFFE8E8E8
    };
    // Thèmes : nom, fond, accent
    static final String[] THEME_NAMES = {"Néon cyan", "Magenta", "Matrix", "Or", "Glace"};
    static final int[] THEME_BG = {0xFF05070D, 0xFF0B0510, 0xFF020A04, 0xFF0C0A05, 0xFF0A1018};
    static final int[] THEME_ACCENT = {0xFF00E5FF, 0xFFFF2BD6, 0xFF39FF14, 0xFFFFC93C, 0xFFB8E6FF};
    static final int SURFACE = 0xFF12151D;
    static final int FIELD = 0xFF1B1F2A;
    static final Typeface MONO = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    static final String HOME = "https://www.google.com";

    // ---------- Données ----------
    static class Tile {
        String name = "", url = HOME, last = null;
        int color;
        int zoom = 100;
        int refresh = 0; // minutes, 0 = jamais
    }

    static class Fav {
        String name, url;
        Fav(String n, String u) { name = n; url = u; }
    }

    static class Page {
        String id, name;
        List<Tile> tiles = new ArrayList<>();
    }

    private final List<Page> pages = new ArrayList<>();
    private final List<Fav> favs = new ArrayList<>();
    private int current = 0;
    private int theme = 0;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock;

    // ---------- Vues ----------
    private LinearLayout tabs;
    private FrameLayout content;
    private final Map<String, PageView> built = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("carres", MODE_PRIVATE);
        CookieManager.getInstance().setAcceptCookie(true);
        theme = Math.min(prefs.getInt("theme", 0), THEME_NAMES.length - 1);
        load();
        getWindow().setStatusBarColor(bg());
        getWindow().setNavigationBarColor(bg());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg());

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(6), dp(6), dp(6), dp(4));
        hs.addView(tabs);
        head.addView(hs, new LinearLayout.LayoutParams(0, -2, 1f));
        clock = new TextView(this);
        clock.setTypeface(MONO);
        clock.setTextSize(14);
        clock.setTextColor(accent());
        clock.setPadding(dp(8), 0, dp(12), 0);
        head.addView(clock);
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));
        tickClock();

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        FrameLayout stage = new FrameLayout(this);
        stage.addView(root, new FrameLayout.LayoutParams(-1, -1));
        if (savedInstanceState == null) stage.addView(buildSplash(), new FrameLayout.LayoutParams(-1, -1));
        setContentView(stage);

        String wanted = getIntent().getStringExtra("page");
        int idx = indexOf(wanted);
        showPage(idx >= 0 ? idx : Math.min(prefs.getInt("current", 0), pages.size() - 1));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        int idx = indexOf(intent.getStringExtra("page"));
        if (idx >= 0) showPage(idx);
    }

    // ---------- Sauvegarde ----------
    private void load() {
        pages.clear();
        try {
            String raw = prefs.getString("config", null);
            if (raw != null) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject po = arr.getJSONObject(i);
                    Page p = new Page();
                    p.id = po.getString("id");
                    p.name = po.getString("name");
                    JSONArray ta = po.getJSONArray("tiles");
                    for (int k = 0; k < ta.length(); k++) {
                        JSONObject to = ta.getJSONObject(k);
                        Tile t = new Tile();
                        t.name = to.optString("name", "");
                        t.url = to.optString("url", HOME);
                        t.last = to.has("last") ? to.optString("last", null) : null;
                        t.color = to.optInt("color", PALETTE[k % PALETTE.length]);
                        t.zoom = to.optInt("zoom", 100);
                        t.refresh = to.optInt("refresh", 0);
                        p.tiles.add(t);
                    }
                    if (!p.tiles.isEmpty()) pages.add(p);
                }
            }
        } catch (Exception e) {
            pages.clear();
        }
        favs.clear();
        try {
            JSONArray fa = new JSONArray(prefs.getString("favs", "[]"));
            for (int i = 0; i < fa.length(); i++) {
                JSONObject fo = fa.getJSONObject(i);
                favs.add(new Fav(fo.optString("name", ""), fo.optString("url", HOME)));
            }
        } catch (Exception ignored) {
        }
        if (pages.isEmpty()) {
            Page p = newPage("Resto", 4);
            set(p.tiles.get(0), "Biborne", "https://www.google.com/search?q=Biborne+Manager");
            set(p.tiles.get(1), "Uber Eats", "https://merchants.ubereats.com/manager/");
            set(p.tiles.get(2), "Recherche", HOME);
            set(p.tiles.get(3), "Mails", "https://mail.google.com");
            pages.add(p);
            save();
        }
    }

    private void set(Tile t, String name, String url) {
        t.name = name;
        t.url = url;
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Page p : pages) {
                JSONObject po = new JSONObject();
                po.put("id", p.id);
                po.put("name", p.name);
                JSONArray ta = new JSONArray();
                for (Tile t : p.tiles) {
                    JSONObject to = new JSONObject();
                    to.put("name", t.name);
                    to.put("url", t.url);
                    if (t.last != null) to.put("last", t.last);
                    to.put("color", t.color);
                    to.put("zoom", t.zoom);
                    to.put("refresh", t.refresh);
                    ta.put(to);
                }
                po.put("tiles", ta);
                arr.put(po);
            }
            JSONArray fa = new JSONArray();
            for (Fav f : favs) {
                JSONObject fo = new JSONObject();
                fo.put("name", f.name);
                fo.put("url", f.url);
                fa.put(fo);
            }
            prefs.edit().putString("config", arr.toString()).putString("favs", fa.toString())
                    .putInt("current", current).putInt("theme", theme).apply();
        } catch (Exception ignored) {
        }
    }

    private Page newPage(String name, int count) {
        Page p = new Page();
        p.id = "p" + System.currentTimeMillis();
        p.name = name;
        for (int i = 0; i < count; i++) {
            Tile t = new Tile();
            t.color = PALETTE[i % PALETTE.length];
            p.tiles.add(t);
        }
        return p;
    }

    private int indexOf(String id) {
        if (id == null) return -1;
        for (int i = 0; i < pages.size(); i++) if (pages.get(i).id.equals(id)) return i;
        return -1;
    }

    // ---------- Onglets ----------
    private void renderTabs() {
        tabs.removeAllViews();
        for (int i = 0; i < pages.size(); i++) {
            final int idx = i;
            Button b = pill(pages.get(i).name, i == current);
            b.setOnClickListener(v -> showPage(idx));
            b.setOnLongClickListener(v -> { showPage(idx); editPage(); return true; });
            tabs.addView(b);
        }
        Button add = pill("+ Page", false);
        add.setOnClickListener(v -> addPage());
        tabs.addView(add);
        Button gear = pill("Page ⚙", false);
        gear.setOnClickListener(v -> editPage());
        tabs.addView(gear);
        Button menu = pill("✦", false);
        menu.setOnClickListener(v -> globalMenu());
        tabs.addView(menu);
    }

    private Button pill(String label, boolean on) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(MONO);
        b.setTextColor(on ? bg() : accent());
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(18));
        g.setColor(on ? accent() : Color.TRANSPARENT);
        g.setStroke(dp(1), withAlpha(accent(), on ? 255 : 110));
        b.setBackground(g);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(dp(36));
        b.setPadding(dp(14), 0, dp(14), 0);
        haptic(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private void showPage(int idx) {
        current = Math.max(0, Math.min(idx, pages.size() - 1));
        Page p = pages.get(current);
        PageView pv = built.get(p.id);
        if (pv == null) {
            pv = new PageView(p);
            built.put(p.id, pv);
        }
        boolean fresh = pv.root.getParent() == null && !pv.shown;
        content.removeAllViews();
        content.addView(pv.root, new FrameLayout.LayoutParams(-1, -1));
        if (fresh) { pv.shown = true; pv.animateIn(); }
        else {
            pv.root.setAlpha(0f);
            pv.root.setTranslationX(dp(24));
            pv.root.animate().alpha(1f).translationX(0).setDuration(180).start();
        }
        // Économie de batterie : seules les pages affichées tournent
        for (PageView other : built.values()) other.setActive(other == pv);
        renderTabs();
        save();
    }

    private void rebuild(Page p) {
        PageView old = built.remove(p.id);
        if (old != null) old.destroy();
    }

    // ---------- Pages : ajouter / régler ----------
    private void addPage() {
        LinearLayout box = form();
        EditText name = field("Nom de la page (ex. Perso, Musique…)", "");
        box.addView(label("Nom"));
        box.addView(name);
        final int[] count = {4};
        box.addView(label("Nombre de carrés"));
        box.addView(countPicker(count));
        new AlertDialog.Builder(this)
                .setTitle("Nouvelle page")
                .setView(wrap(box))
                .setPositiveButton("Créer", (d, w) -> {
                    String n = name.getText().toString().trim();
                    Page p = newPage(n.isEmpty() ? "Page " + (pages.size() + 1) : n, count[0]);
                    pages.add(p);
                    showPage(pages.size() - 1);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void editPage() {
        final Page p = pages.get(current);
        LinearLayout box = form();
        EditText name = field("Nom de la page", p.name);
        box.addView(label("Nom"));
        box.addView(name);
        final int[] count = {p.tiles.size()};
        box.addView(label("Nombre de carrés"));
        box.addView(countPicker(count));

        Button shortcut = actionButton("Ajouter cette page sur l'écran d'accueil");
        shortcut.setOnClickListener(v -> pinShortcut(p));
        box.addView(shortcut);

        Button del = actionButton("Supprimer cette page");
        del.setTextColor(0xFFD8352A);
        box.addView(del);

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Réglages de la page")
                .setView(wrap(box))
                .setPositiveButton("Enregistrer", (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (!n.isEmpty()) p.name = n;
                    if (count[0] != p.tiles.size()) {
                        while (p.tiles.size() < count[0]) {
                            Tile t = new Tile();
                            t.color = PALETTE[p.tiles.size() % PALETTE.length];
                            p.tiles.add(t);
                        }
                        while (p.tiles.size() > count[0]) p.tiles.remove(p.tiles.size() - 1);
                        rebuild(p);
                    }
                    showPage(current);
                })
                .setNegativeButton("Annuler", null)
                .create();
        del.setOnClickListener(v -> {
            if (pages.size() < 2) {
                Toast.makeText(this, "Il faut garder au moins une page", Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this)
                    .setMessage("Supprimer la page « " + p.name + " » ?")
                    .setPositiveButton("Supprimer", (d2, w2) -> {
                        rebuild(p);
                        pages.remove(p);
                        dlg.dismiss();
                        showPage(Math.max(0, current - 1));
                    })
                    .setNegativeButton("Annuler", null)
                    .show();
        });
        dlg.show();
    }

    private View countPicker(final int[] count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final List<Button> btns = new ArrayList<>();
        for (int n = 1; n <= 6; n++) {
            final int val = n;
            Button b = new Button(this);
            b.setText(String.valueOf(n));
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            btns.add(b);
            b.setOnClickListener(v -> {
                count[0] = val;
                styleCount(btns, val);
            });
            row.addView(b, new LinearLayout.LayoutParams(0, dp(44), 1f));
        }
        styleCount(btns, count[0]);
        return row;
    }

    private void styleCount(List<Button> btns, int val) {
        for (int i = 0; i < btns.size(); i++) {
            boolean on = i + 1 == val;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(10));
            g.setColor(on ? accent() : 0xFFE6E6E2);
            btns.get(i).setBackground(g);
            btns.get(i).setTextColor(on ? bg() : 0xFF151515);
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) btns.get(i).getLayoutParams();
            if (lp != null) { lp.setMargins(dp(2), 0, dp(2), 0); btns.get(i).setLayoutParams(lp); }
        }
    }

    private void pinShortcut(Page p) {
        if (Build.VERSION.SDK_INT < 26) {
            Toast.makeText(this, "Pas disponible sur cette version d'Android", Toast.LENGTH_SHORT).show();
            return;
        }
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            Toast.makeText(this, "Ton écran d'accueil ne permet pas les raccourcis", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, MainActivity.class);
        intent.setAction(Intent.ACTION_VIEW);
        intent.putExtra("page", p.id);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int color = p.tiles.isEmpty() ? PALETTE[0] : p.tiles.get(0).color;
        ShortcutInfo info = new ShortcutInfo.Builder(this, "page-" + p.id)
                .setShortLabel(p.name)
                .setIcon(Icon.createWithBitmap(letterIcon(p.name, color)))
                .setIntent(intent)
                .build();
        sm.requestPinShortcut(info, null);
    }

    private Bitmap letterIcon(String name, int color) {
        int s = dp(48);
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(bg());
        c.drawCircle(s / 2f, s / 2f, s / 2f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s * 0.06f);
        paint.setColor(color);
        c.drawCircle(s / 2f, s / 2f, s / 2f - s * 0.06f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(s * 0.5f);
        paint.setTypeface(MONO);
        paint.setTextAlign(Paint.Align.CENTER);
        String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
        float y = s / 2f - (paint.descent() + paint.ascent()) / 2f;
        c.drawText(letter, s / 2f, y, paint);
        return bmp;
    }

    // ---------- Une page de carrés ----------
    class PageView {
        final Page page;
        final LinearLayout root;
        final List<LinearLayout> rows = new ArrayList<>();
        final List<TileView> tiles = new ArrayList<>();
        int expanded = -1;
        int focused = 0;
        boolean shown = false;

        // Entrée en cascade des carrés
        void animateIn() {
            for (int i = 0; i < tiles.size(); i++) {
                View v = tiles.get(i).pane;
                v.setAlpha(0f);
                v.setScaleX(0.86f);
                v.setScaleY(0.86f);
                v.setTranslationY(dp(28));
                v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0)
                        .setStartDelay(450 + i * 90L).setDuration(380)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
            }
        }

        PageView(Page page) {
            this.page = page;
            root = new LinearLayout(MainActivity.this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(4), dp(2), dp(4), dp(4));
            int n = page.tiles.size();
            int cols = n <= 3 ? 1 : 2;
            int rowCount = (n + cols - 1) / cols;
            for (int r = 0; r < rowCount; r++) {
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                root.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
                rows.add(row);
            }
            for (int i = 0; i < n; i++) {
                TileView tv = new TileView(this, page.tiles.get(i), i);
                tiles.add(tv);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                rows.get(i / cols).addView(tv.pane, lp);
            }
        }

        void toggleExpand(int i) {
            int cols = page.tiles.size() <= 3 ? 1 : 2;
            if (expanded == i) {
                expanded = -1;
                for (TileView t : tiles) t.pane.setVisibility(View.VISIBLE);
                for (LinearLayout r : rows) r.setVisibility(View.VISIBLE);
            } else {
                expanded = i;
                for (int k = 0; k < tiles.size(); k++)
                    tiles.get(k).pane.setVisibility(k == i ? View.VISIBLE : View.GONE);
                for (int r = 0; r < rows.size(); r++)
                    rows.get(r).setVisibility(r == i / cols ? View.VISIBLE : View.GONE);
            }
            boolean multi = expanded >= 0 && tiles.size() > 1;
            for (TileView t : tiles) {
                t.prev.setVisibility(multi ? View.VISIBLE : View.GONE);
                t.next.setVisibility(multi ? View.VISIBLE : View.GONE);
            }
            focused = i;
        }

        // En plein écran : passer au carré précédent / suivant
        void step(int from, int dir) {
            int n = tiles.size();
            int to = ((from + dir) % n + n) % n;
            expanded = -1;
            toggleExpand(to);
        }

        void setActive(boolean on) {
            for (TileView t : tiles) {
                if (on) t.web.onResume(); else t.web.onPause();
            }
        }

        void destroy() {
            for (TileView t : tiles) {
                handler.removeCallbacks(t.refresher);
                ViewGroup parent = (ViewGroup) t.web.getParent();
                if (parent != null) parent.removeView(t.web);
                t.web.destroy();
            }
            ViewGroup parent = (ViewGroup) root.getParent();
            if (parent != null) parent.removeView(root);
        }
    }

    // ---------- Un carré ----------
    class TileView {
        final PageView owner;
        final Tile tile;
        final LinearLayout pane;
        EditText bar;
        WebView web;
        Button prev, next;
        final Runnable refresher = new Runnable() {
            @Override
            public void run() {
                if (tile.refresh > 0) {
                    web.reload();
                    handler.postDelayed(this, tile.refresh * 60_000L);
                }
            }
        };

        void scheduleRefresh() {
            handler.removeCallbacks(refresher);
            if (tile.refresh > 0) handler.postDelayed(refresher, tile.refresh * 60_000L);
        }

        TileView(PageView owner, Tile tile, int index) {
            this.owner = owner;
            this.tile = tile;

            pane = new LinearLayout(MainActivity.this);
            pane.setOrientation(LinearLayout.VERTICAL);
            pane.setPadding(dp(4), dp(4), dp(4), dp(4));
            pane.setClipToOutline(true);
            paint();

            LinearLayout top = new LinearLayout(MainActivity.this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            bar = new EditText(MainActivity.this);
            bar.setSingleLine(true);
            bar.setTextSize(13);
            refreshTitle();
            bar.setTextColor(0xFFE8ECF5);
            bar.setHintTextColor(withAlpha(tile.color, 170));
            bar.setTypeface(Typeface.MONOSPACE);
            bar.setImeOptions(EditorInfo.IME_ACTION_GO);
            bar.setSelectAllOnFocus(true);
            GradientDrawable fb = new GradientDrawable();
            fb.setColor(FIELD);
            fb.setCornerRadius(dp(10));
            bar.setBackground(fb);
            bar.setPadding(dp(10), dp(6), dp(10), dp(6));
            bar.setOnEditorActionListener((v, actionId, event) -> {
                boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN;
                if (actionId == EditorInfo.IME_ACTION_GO || enter) {
                    web.loadUrl(toUrl(bar.getText().toString()));
                    hideKeyboard(bar);
                    web.requestFocus();
                    return true;
                }
                return false;
            });
            bar.setOnFocusChangeListener((v, has) -> { if (has) owner.focused = index; });

            Button grow = iconButton("⤢");
            grow.setTextColor(tile.color);
            grow.setOnClickListener(v -> owner.toggleExpand(index));
            Button more = iconButton("⋯");
            more.setTextColor(tile.color);
            more.setOnClickListener(v -> quickMenu(this, index));

            prev = iconButton("◀");
            prev.setOnClickListener(v -> owner.step(index, -1));
            next = iconButton("▶");
            next.setOnClickListener(v -> owner.step(index, 1));
            prev.setVisibility(View.GONE);
            next.setVisibility(View.GONE);

            top.addView(prev);
            top.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
            top.addView(next);
            top.addView(grow);
            top.addView(more);

            final ProgressBar progress = new ProgressBar(MainActivity.this, null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(100);
            progress.setVisibility(View.GONE);

            web = new WebView(MainActivity.this);
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setLoadWithOverviewMode(true);
            s.setUseWideViewPort(true);
            s.setSupportZoom(true);
            s.setBuiltInZoomControls(true);
            s.setDisplayZoomControls(false);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
            web.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                    String scheme = req.getUrl().getScheme();
                    if ("http".equals(scheme) || "https".equals(scheme)) return false;
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, req.getUrl()));
                    } catch (Exception ignored) {
                    }
                    return true;
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    if (!bar.hasFocus()) bar.setText(url);
                    applyZoom();
                    tile.last = url;
                    save();
                    CookieManager.getInstance().flush();
                }
            });
            web.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onProgressChanged(WebView view, int p) {
                    progress.setProgress(p);
                    progress.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
                }
            });
            web.setOnTouchListener((v, e) -> { owner.focused = index; return false; });

            pane.addView(top, new LinearLayout.LayoutParams(-1, -2));
            pane.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, 0, 1f);
            wl.topMargin = dp(4);
            pane.addView(web, wl);

            web.setBackgroundColor(SURFACE);
            web.loadUrl(tile.last != null ? tile.last : tile.url);
            scheduleRefresh();
        }

        void paint() {
            GradientDrawable g = new GradientDrawable();
            g.setColor(SURFACE);
            g.setCornerRadius(dp(16));
            g.setStroke(dp(2), tile.color);
            pane.setBackground(g);
            if (bar != null) bar.setHintTextColor(withAlpha(tile.color, 170));
        }

        void refreshTitle() {
            bar.setHint(tile.name.isEmpty() ? "Rechercher ou adresse" : tile.name + " · rechercher");
        }

        void applyZoom() {
            String z = tile.zoom == 100 ? "''" : "'" + (tile.zoom / 100f) + "'";
            web.evaluateJavascript("document.documentElement.style.zoom=" + z + ";", null);
        }
    }

    private void quickMenu(final TileView tv, final int index) {
        final Tile t = tv.tile;
        LinearLayout box = form();

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        Button back = actionButton("‹ Retour");
        Button reload = actionButton("↻ Recharger");
        nav.addView(back, new LinearLayout.LayoutParams(0, -2, 1f));
        nav.addView(reload, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(nav);

        box.addView(label("Zoom de la page"));
        LinearLayout zr = new LinearLayout(this);
        zr.setOrientation(LinearLayout.HORIZONTAL);
        zr.setGravity(Gravity.CENTER_VERTICAL);
        Button minus = actionButton("−");
        final TextView zl = new TextView(this);
        zl.setGravity(Gravity.CENTER);
        zl.setTextSize(18);
        zl.setTypeface(Typeface.DEFAULT_BOLD);
        zl.setText(t.zoom + " %");
        Button plus = actionButton("+");
        zr.addView(minus, new LinearLayout.LayoutParams(0, -2, 1f));
        zr.addView(zl, new LinearLayout.LayoutParams(0, -2, 1f));
        zr.addView(plus, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(zr);
        Button zreset = actionButton("Zoom normal (100 %)");
        box.addView(zreset);

        box.addView(label("Actualiser tout seul"));
        LinearLayout rr = new LinearLayout(this);
        rr.setOrientation(LinearLayout.HORIZONTAL);
        final int[] opts = {0, 1, 5, 15};
        final String[] optNames = {"Jamais", "1 min", "5 min", "15 min"};
        final List<Button> rbtns = new ArrayList<>();
        for (int k = 0; k < opts.length; k++) {
            final int val = opts[k];
            Button b = new Button(this);
            b.setText(optNames[k]);
            b.setAllCaps(false);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            rbtns.add(b);
            b.setOnClickListener(v -> {
                t.refresh = val;
                tv.scheduleRefresh();
                save();
                styleChoice(rbtns, indexOfInt(opts, val));
            });
            rr.addView(b, new LinearLayout.LayoutParams(0, dp(44), 1f));
        }
        styleChoice(rbtns, indexOfInt(opts, t.refresh));
        box.addView(rr);

        box.addView(label("Sites sauvés"));
        LinearLayout fr = new LinearLayout(this);
        fr.setOrientation(LinearLayout.HORIZONTAL);
        Button saveSite = actionButton("★ Sauver ce site");
        Button openSite = actionButton("☆ Mes sites");
        fr.addView(saveSite, new LinearLayout.LayoutParams(0, -2, 1f));
        fr.addView(openSite, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(fr);

        Button grow = actionButton(tv.owner.expanded == index ? "Revenir à tous les carrés" : "Agrandir en plein écran");
        box.addView(grow);
        Button settings = actionButton("Régler ce carré (nom, couleur, page de départ)");
        box.addView(settings);

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(wrap(box))
                .setPositiveButton("Fermer", null)
                .create();
        back.setOnClickListener(v -> { if (tv.web.canGoBack()) tv.web.goBack(); dlg.dismiss(); });
        reload.setOnClickListener(v -> { tv.web.reload(); dlg.dismiss(); });
        minus.setOnClickListener(v -> { t.zoom = Math.max(25, t.zoom - 10); zl.setText(t.zoom + " %"); tv.applyZoom(); save(); });
        plus.setOnClickListener(v -> { t.zoom = Math.min(250, t.zoom + 10); zl.setText(t.zoom + " %"); tv.applyZoom(); save(); });
        zreset.setOnClickListener(v -> { t.zoom = 100; zl.setText("100 %"); tv.applyZoom(); save(); });
        grow.setOnClickListener(v -> { tv.owner.toggleExpand(index); dlg.dismiss(); });
        settings.setOnClickListener(v -> { dlg.dismiss(); editTile(tv); });
        saveSite.setOnClickListener(v -> {
            String url = tv.web.getUrl();
            if (url == null) return;
            String title = tv.web.getTitle();
            favs.add(new Fav(title == null || title.isEmpty() ? url : title, url));
            save();
            Toast.makeText(this, "Site sauvé ★", Toast.LENGTH_SHORT).show();
        });
        openSite.setOnClickListener(v -> { dlg.dismiss(); pickFav(url -> { tv.tile.last = null; tv.web.loadUrl(url); }); });
        dlg.show();
    }

    interface UrlPick { void pick(String url); }

    private void pickFav(final UrlPick cb) {
        if (favs.isEmpty()) {
            Toast.makeText(this, "Aucun site sauvé pour l'instant. Utilise « ★ Sauver ce site ».", Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[favs.size()];
        for (int i = 0; i < favs.size(); i++) names[i] = favs.get(i).name;
        new AlertDialog.Builder(this)
                .setTitle("Mes sites")
                .setItems(names, (d, w) -> cb.pick(favs.get(w).url))
                .setNeutralButton("Supprimer…", (d, w) -> deleteFavs())
                .setNegativeButton("Fermer", null)
                .show();
    }

    private void deleteFavs() {
        final String[] names = new String[favs.size()];
        final boolean[] checked = new boolean[favs.size()];
        for (int i = 0; i < favs.size(); i++) names[i] = favs.get(i).name;
        new AlertDialog.Builder(this)
                .setTitle("Supprimer des sites")
                .setMultiChoiceItems(names, checked, (d, w, c) -> checked[w] = c)
                .setPositiveButton("Supprimer", (d, w) -> {
                    for (int i = favs.size() - 1; i >= 0; i--) if (checked[i]) favs.remove(i);
                    save();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void globalMenu() {
        LinearLayout box = form();
        box.addView(label("Thème"));
        LinearLayout tr = new LinearLayout(this);
        tr.setOrientation(LinearLayout.VERTICAL);
        for (int k = 0; k < THEME_NAMES.length; k++) {
            final int val = k;
            Button b = actionButton((k == theme ? "● " : "○ ") + THEME_NAMES[k]);
            b.setTextColor(THEME_ACCENT[k]);
            GradientDrawable g = new GradientDrawable();
            g.setColor(THEME_BG[k]);
            g.setCornerRadius(dp(10));
            b.setBackground(g);
            b.setOnClickListener(v -> {
                theme = val;
                save();
                recreate();
            });
            tr.addView(b);
        }
        box.addView(tr);

        box.addView(label("Sites sauvés"));
        Button manage = actionButton("Voir / supprimer mes sites");
        manage.setOnClickListener(v -> pickFav(url -> {
            PageView pv = built.get(pages.get(current).id);
            if (pv != null && !pv.tiles.isEmpty()) {
                TileView tv = pv.tiles.get(Math.min(pv.focused, pv.tiles.size() - 1));
                tv.tile.last = null;
                tv.web.loadUrl(url);
            }
        }));
        box.addView(manage);

        box.addView(label("Sauvegarde"));
        Button copy = actionButton("Copier toute ma config");
        copy.setOnClickListener(v -> {
            save();
            try {
                JSONObject all = new JSONObject();
                all.put("app", "mes-carres");
                all.put("pages", new JSONArray(prefs.getString("config", "[]")));
                all.put("favs", new JSONArray(prefs.getString("favs", "[]")));
                all.put("theme", theme);
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Mes Carrés", all.toString()));
                Toast.makeText(this, "Config copiée. Colle-la dans une note pour la garder.", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, "Impossible de copier", Toast.LENGTH_SHORT).show();
            }
        });
        box.addView(copy);
        Button paste = actionButton("Restaurer une config copiée");
        paste.setOnClickListener(v -> {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                ClipData clip = cm.getPrimaryClip();
                String txt = clip == null || clip.getItemCount() == 0 ? "" : String.valueOf(clip.getItemAt(0).coerceToText(this));
                JSONObject all = new JSONObject(txt);
                if (!"mes-carres".equals(all.optString("app"))) throw new Exception();
                JSONArray pa = all.getJSONArray("pages");
                if (pa.length() == 0) throw new Exception();
                new AlertDialog.Builder(this)
                        .setMessage("Remplacer toutes tes pages par la config copiée ?")
                        .setPositiveButton("Remplacer", (d, w) -> {
                            prefs.edit().putString("config", pa.toString())
                                    .putString("favs", all.optJSONArray("favs") == null ? "[]" : all.optJSONArray("favs").toString())
                                    .putInt("theme", all.optInt("theme", 0)).putInt("current", 0).commit();
                            recreate();
                        })
                        .setNegativeButton("Annuler", null)
                        .show();
            } catch (Exception e) {
                Toast.makeText(this, "Copie d'abord une config de Mes Carrés", Toast.LENGTH_LONG).show();
            }
        });
        box.addView(paste);

        new AlertDialog.Builder(this)
                .setTitle("Mes Carrés")
                .setView(wrap(box))
                .setPositiveButton("Fermer", null)
                .show();
    }

    private View buildSplash() {
        final LinearLayout sp = new LinearLayout(this);
        sp.setOrientation(LinearLayout.VERTICAL);
        sp.setGravity(Gravity.CENTER);
        sp.setBackgroundColor(bg());
        sp.setClickable(true);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        grid.setGravity(Gravity.CENTER);
        for (int i = 0; i < 4; i++) {
            View sq = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setColor(Color.TRANSPARENT);
            g.setCornerRadius(dp(6));
            g.setStroke(dp(2), PALETTE[i]);
            sq.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(22), dp(22));
            lp.setMargins(dp(4), 0, dp(4), 0);
            grid.addView(sq, lp);
            sq.setAlpha(0f);
            sq.setRotation(-90f);
            sq.animate().alpha(1f).rotation(0f).setStartDelay(i * 80L).setDuration(300).start();
        }
        sp.addView(grid);

        TextView t = new TextView(this);
        t.setText("MES CARRÉS");
        t.setTypeface(MONO);
        t.setTextSize(26);
        t.setLetterSpacing(0.25f);
        t.setTextColor(accent());
        t.setShadowLayer(dp(10), 0, 0, accent());
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(18), 0, dp(6));
        sp.addView(t);

        TextView sub = new TextView(this);
        sub.setText("> " + pages.size() + " page" + (pages.size() > 1 ? "s" : "") + " · prêt");
        sub.setTypeface(Typeface.MONOSPACE);
        sub.setTextSize(13);
        sub.setTextColor(withAlpha(accent(), 160));
        sub.setGravity(Gravity.CENTER);
        sp.addView(sub);

        t.setAlpha(0f);
        t.animate().alpha(1f).setDuration(350).start();
        sp.postDelayed(() -> sp.animate().alpha(0f).setDuration(300).withEndAction(() -> {
            ViewGroup parent = (ViewGroup) sp.getParent();
            if (parent != null) parent.removeView(sp);
        }).start(), 750);
        return sp;
    }

    private void tickClock() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE);
        clock.setText(f.format(new java.util.Date()));
        handler.postDelayed(this::tickClock, 15_000L);
    }

    private void styleChoice(List<Button> btns, int sel) {
        for (int i = 0; i < btns.size(); i++) {
            boolean on = i == sel;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(10));
            g.setColor(on ? accent() : 0xFFE6E6E2);
            btns.get(i).setBackground(g);
            btns.get(i).setTextColor(on ? bg() : 0xFF151515);
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) btns.get(i).getLayoutParams();
            if (lp != null) { lp.setMargins(dp(2), 0, dp(2), 0); btns.get(i).setLayoutParams(lp); }
        }
    }

    private static int indexOfInt(int[] arr, int v) {
        for (int i = 0; i < arr.length; i++) if (arr[i] == v) return i;
        return 0;
    }

    private void haptic(View v) {
        v.setOnTouchListener((view, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN)
                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            return false;
        });
    }

    int bg() { return THEME_BG[theme]; }

    int accent() { return THEME_ACCENT[theme]; }

    static int withAlpha(int color, int a) { return (color & 0x00FFFFFF) | (a << 24); }

    @Override
    protected void onResume() {
        super.onResume();
        if (!pages.isEmpty()) {
            PageView pv = built.get(pages.get(current).id);
            if (pv != null) pv.setActive(true);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void editTile(final TileView tv) {
        final Tile t = tv.tile;
        LinearLayout box = form();
        EditText name = field("Nom du carré (ex. Uber Eats)", t.name);
        EditText url = field("Adresse de départ", t.url);
        box.addView(label("Nom"));
        box.addView(name);
        box.addView(label("Page de départ"));
        box.addView(url);
        Button useCurrent = actionButton("Utiliser la page affichée maintenant");
        useCurrent.setOnClickListener(v -> url.setText(tv.web.getUrl()));
        box.addView(useCurrent);

        box.addView(label("Couleur"));
        final int[] chosen = {t.color};
        LinearLayout colors = new LinearLayout(this);
        colors.setOrientation(LinearLayout.HORIZONTAL);
        final List<View> swatches = new ArrayList<>();
        for (final int c : PALETTE) {
            View sw = new View(this);
            swatches.add(sw);
            sw.setOnClickListener(v -> { chosen[0] = c; styleSwatches(swatches, c); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            colors.addView(sw, lp);
        }
        styleSwatches(swatches, t.color);
        box.addView(colors);

        new AlertDialog.Builder(this)
                .setTitle("Régler ce carré")
                .setView(wrap(box))
                .setPositiveButton("Enregistrer", (d, w) -> {
                    t.name = name.getText().toString().trim();
                    String newUrl = toUrl(url.getText().toString());
                    boolean changed = !newUrl.equals(t.url);
                    t.url = newUrl;
                    t.color = chosen[0];
                    tv.paint();
                    tv.refreshTitle();
                    if (changed) {
                        t.last = null;
                        tv.web.loadUrl(newUrl);
                    }
                    save();
                })
                .setNeutralButton("Retour au départ", (d, w) -> {
                    t.last = null;
                    tv.web.loadUrl(t.url);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void styleSwatches(List<View> swatches, int selected) {
        for (int i = 0; i < swatches.size(); i++) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(PALETTE[i]);
            g.setCornerRadius(dp(18));
            if (PALETTE[i] == selected) g.setStroke(dp(3), 0xFF151515);
            swatches.get(i).setBackground(g);
        }
    }

    // ---------- Petits outils ----------
    private String toUrl(String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return HOME;
        if (t.startsWith("http://") || t.startsWith("https://")) return t;
        if (!t.contains(" ") && t.contains(".")) return "https://" + t;
        return "https://www.google.com/search?q=" + Uri.encode(t);
    }

    @Override
    public void onBackPressed() {
        PageView pv = built.get(pages.get(current).id);
        if (pv != null && pv.focused < pv.tiles.size()) {
            WebView w = pv.tiles.get(pv.focused).web;
            if (w.canGoBack()) { w.goBack(); return; }
        }
        if (pv != null && pv.expanded >= 0) { pv.toggleExpand(pv.expanded); return; }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        for (PageView pv : built.values()) pv.setActive(false);
        CookieManager.getInstance().flush();
        save();
    }

    private LinearLayout form() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        return box;
    }

    private View wrap(View v) {
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        return sv;
    }

    private TextView label(String s) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, dp(12), 0, dp(4));
        return tv;
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setText(value);
        return e;
    }

    private Button actionButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private Button iconButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(18);
        b.setTextColor(accent());
        haptic(b);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setMinWidth(0);
        b.setMinimumWidth(dp(36));
        b.setMinHeight(0);
        b.setMinimumHeight(dp(40));
        b.setPadding(dp(4), 0, dp(4), 0);
        b.setAllCaps(false);
        return b;
    }

    private void hideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
