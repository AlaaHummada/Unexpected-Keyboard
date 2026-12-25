package juloo.keyboard2.editor;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.graphics.PixelFormat;
import android.os.Build;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import juloo.keyboard2.R;

/** The text editor in a small window above other apps. It can be moved and
    resized, and the app behind can still be used: touching outside gives the
    keyboard back to it. Dragged to the left or right edge of the screen, it
    hides and leaves a small tab, see [EdgeTab]. */
public final class MiniEditor extends Dialog implements EditorPanel.Host
{
  static MiniEditor _shown = null;

  final EditorPanel _panel;
  final SharedPreferences _prefs;
  final Context _app;
  final int _min_w, _min_h;
  /** Shown instead of the window when it's hidden, [null] otherwise. */
  EdgeTab _tab = null;
  View _root;

  static boolean allowed(Context ctx)
  {
    return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx);
  }

  static void set_last_mini(Context ctx, boolean mini)
  {
    ctx.getSharedPreferences("editor", Context.MODE_PRIVATE).edit()
      .putBoolean("last_mini", mini).apply();
  }

  /** Open the editor the way it was last used, or close the small window. */
  public static void toggle(Context ctx)
  {
    if (_shown != null)
    {
      if (_shown._tab != null)
        _shown.unhide();
      else
        dismiss_shown();
      return;
    }
    boolean mini = ctx.getSharedPreferences("editor", Context.MODE_PRIVATE)
      .getBoolean("last_mini", false);
    if (mini && allowed(ctx))
      show(ctx.getApplicationContext());
    else
      open_full(ctx, null);
  }

  static void open_full(Context ctx, String action)
  {
    Intent i = new Intent(ctx, EditorActivity.class);
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    if (action != null)
      i.putExtra(EditorActivity.EXTRA_DO, action);
    ctx.startActivity(i);
  }

  static void show(Context app)
  {
    dismiss_shown();
    try
    {
      MiniEditor m = new MiniEditor(app);
      m.show();
      _shown = m;
      set_last_mini(app, true);
    }
    catch (WindowManager.BadTokenException _e) // Permission removed
    {
      open_full(app, null);
    }
  }

  static void dismiss_shown()
  {
    if (_shown != null)
      _shown.dismiss();
  }

  MiniEditor(Context app)
  {
    super(new ContextThemeWrapper(app, R.style.miniEditorTheme),
        R.style.miniEditorTheme);
    _app = app;
    _prefs = app.getSharedPreferences("editor", Context.MODE_PRIVATE);
    Window w = getWindow();
    w.setType(Build.VERSION.SDK_INT >= 26
        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        : WindowManager.LayoutParams.TYPE_PHONE);
    w.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
    w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    // The window is moved above the keyboard when they overlap
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    w.setFormat(PixelFormat.TRANSLUCENT);
    setCanceledOnTouchOutside(false);
    _panel = new EditorPanel(getContext(), true, this);
    _min_w = _panel._s.dp(260);
    _min_h = _panel._s.dp(180);
    _root = build();
    setContentView(_root);
    place();
  }

  private View build()
  {
    FrameLayout root = new FrameLayout(getContext()) {
      @Override
      public boolean dispatchTouchEvent(MotionEvent ev)
      {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN)
          set_focusable(true);
        return super.dispatchTouchEvent(ev);
      }
    };
    int b = Math.max(1, _panel._s.dp(1));
    GradientDrawable bg = _panel._s.box(_panel._s.bg, 12);
    bg.setStroke(b, _panel._s.accent);
    root.setBackground(bg);
    root.setPadding(b, b, b, b);
    root.setClipToOutline(true);
    root.addView(_panel, new FrameLayout.LayoutParams(-1, -1));
    TextView corner = _panel._s.text("◢", 18, _panel._s.accent);
    corner.setGravity(Gravity.BOTTOM | Gravity.END);
    corner.setPadding(0, 0, _panel._s.dp(4), 0);
    corner.setContentDescription(getContext().getString(R.string.editor_resize));
    int c = _panel._s.dp(40);
    root.addView(corner, new FrameLayout.LayoutParams(c, c, Gravity.BOTTOM | Gravity.END));
    corner.setOnTouchListener(new Drag(true));
    _panel._title.setOnTouchListener(new Drag(false));
    return root;
  }

  /** Move or resize the window. */
  final class Drag implements View.OnTouchListener
  {
    final boolean _resize;
    float _x, _y;
    int _a, _b;
    /** Edge where the window will hide when released: -1 left, 1 right. */
    int _edge = 0;
    Drag(boolean resize) { _resize = resize; }

    public boolean onTouch(View _v, MotionEvent ev)
    {
      WindowManager.LayoutParams p = getWindow().getAttributes();
      switch (ev.getActionMasked())
      {
        case MotionEvent.ACTION_DOWN:
          _x = ev.getRawX();
          _y = ev.getRawY();
          _a = _resize ? p.width : p.x;
          _b = _resize ? p.height : p.y;
          return true;
        case MotionEvent.ACTION_MOVE:
          int a = _a + (int)(ev.getRawX() - _x), b = _b + (int)(ev.getRawY() - _y);
          if (_resize)
            set_geometry(p.x, p.y, a, b);
          else
          {
            set_geometry(a, b, p.width, p.height);
            // Slide the content past the edge
            _root.setTranslationX(a - getWindow().getAttributes().x);
            int edge = edge_at(_x, ev.getRawX(),
                _app.getResources().getDisplayMetrics().widthPixels,
                _panel._s.density);
            if (edge != _edge)
            {
              _edge = edge;
              _root.setAlpha(edge == 0 ? 1f : 0.5f);
              if (edge != 0)
                _root.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            }
          }
          return true;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          int e = (ev.getActionMasked() == MotionEvent.ACTION_UP) ? _edge : 0;
          _edge = 0;
          _root.setTranslationX(0);
          _root.setAlpha(1f);
          _prefs.edit().putInt("x", p.x).putInt("y", p.y).putInt("w", p.width)
            .putInt("h", p.height).apply();
          if (e != 0)
            hide_at(e, (int)ev.getRawY());
          return true;
      }
      return false;
    }
  }

  /** Edge reached by a finger that was dragged from [from] to [x]. */
  static int edge_at(float from, float x, int screen_w, float density)
  {
    if (Math.abs(x - from) < 32 * density) // Not on purpose
      return 0;
    if (x < 28 * density && x < from) return -1;
    if (x > screen_w - 28 * density && x > from) return 1;
    return 0;
  }

  public void hide_to_edge()
  {
    WindowManager.LayoutParams p = getWindow().getAttributes();
    hide_at(_prefs.getInt("tab_side", 1), p.y + _panel._s.dp(60));
  }

  /** Hide the window, leaving a tab on the left (-1) or right (1) edge. [y]
      is the center of the tab. */
  void hide_at(int side, int y)
  {
    if (_tab != null)
      return;
    set_focusable(false);
    _panel.flush();
    EdgeTab tab = new EdgeTab(this, side);
    if (!tab.attach(y))
      return;
    _tab = tab;
    _prefs.edit().putInt("tab_side", side).apply();
    hide();
  }

  /** The app behind keeps the keyboard until the window is touched. */
  void unhide()
  {
    if (_tab == null)
      return;
    _tab.detach();
    _tab = null;
    place(); // The screen might have been rotated
    show();
  }

  void place()
  {
    DisplayMetrics dm = _app.getResources().getDisplayMetrics();
    int w = Math.min((int)(dm.widthPixels * 0.92f), _panel._s.dp(420));
    set_geometry(_prefs.getInt("x", (dm.widthPixels - w) / 2),
        _prefs.getInt("y", _panel._s.dp(48)), _prefs.getInt("w", w),
        _prefs.getInt("h", (int)(dm.heightPixels * 0.36f)));
  }

  /** Keep the window inside of the screen. */
  void set_geometry(int x, int y, int w, int h)
  {
    DisplayMetrics dm = _app.getResources().getDisplayMetrics();
    WindowManager.LayoutParams p = getWindow().getAttributes();
    p.gravity = Gravity.TOP | Gravity.LEFT;
    p.width = clamp(w, _min_w, dm.widthPixels);
    p.height = clamp(h, _min_h, dm.heightPixels);
    p.x = clamp(x, 0, dm.widthPixels - p.width);
    p.y = clamp(y, 0, dm.heightPixels - p.height);
    getWindow().setAttributes(p);
  }

  static int clamp(int v, int min, int max)
  {
    return Math.max(min, Math.min(Math.max(min, max), v));
  }

  /** When not focusable, the app behind has the keyboard. */
  void set_focusable(boolean f)
  {
    WindowManager.LayoutParams p = getWindow().getAttributes();
    int flag = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
    if (((p.flags & flag) == 0) == f)
      return;
    if (f)
    {
      getWindow().clearFlags(flag);
      // The keyboard can only open once the window has the focus
      _panel.postDelayed(new Runnable() { public void run() {
        if (!isShowing() || _tab != null || _panel._sheet.getVisibility() == View.VISIBLE)
          return;
        _panel._text.requestFocus();
        ((InputMethodManager)_app.getSystemService(Context.INPUT_METHOD_SERVICE))
          .showSoftInput(_panel._text, 0);
      }}, 200);
    }
    else
    {
      _panel.flush();
      getWindow().addFlags(flag);
    }
    _panel.setAlpha(f ? 1f : 0.85f);
  }

  @Override
  public boolean onTouchEvent(MotionEvent ev)
  {
    if (ev.getActionMasked() == MotionEvent.ACTION_OUTSIDE)
    {
      set_focusable(false);
      return true;
    }
    return super.onTouchEvent(ev);
  }

  @Override
  public void onBackPressed()
  {
    // Don't close the window by accident: go back to the app behind
    if (!_panel.hide_sheet())
      set_focusable(false);
  }

  @Override
  protected void onStop()
  {
    super.onStop();
    _panel._handler.removeCallbacksAndMessages(null);
    _panel.flush();
    if (_tab != null)
      _tab.detach();
    _tab = null;
    if (_shown == this)
      _shown = null;
  }

  // Implementation of [EditorPanel.Host]

  public void close() { dismiss(); }

  public void toggle_mini() { leave(null); }
  public void open_file() { leave(EditorActivity.DO_OPEN); }
  public void save_file_as(String _name) { leave(EditorActivity.DO_SAVE); }

  public void save_pdf_as(String _name) { leave(EditorActivity.DO_PDF); }
  public void import_font() { leave(EditorActivity.DO_FONT); }

  public void share_file(android.net.Uri uri, String type)
  {
    set_focusable(false);
    juloo.keyboard2.art.PictureTextView.share(_app, uri, type);
  }

  private void leave(String action)
  {
    dismiss();
    open_full(_app, action);
  }

  public void share(String text)
  {
    set_focusable(false);
    Intent i = EditorActivity.share_intent(text);
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    _app.startActivity(i);
  }

  public void add_to_home() { add_to_home(_app); }

  static void add_to_home(Context ctx)
  {
    if (Build.VERSION.SDK_INT < 26)
      return;
    android.content.pm.ShortcutManager sm =
      ctx.getSystemService(android.content.pm.ShortcutManager.class);
    if (sm == null || !sm.isRequestPinShortcutSupported())
      return;
    Intent i = new Intent(ctx, EditorActivity.class);
    i.setAction(Intent.ACTION_MAIN);
    sm.requestPinShortcut(new android.content.pm.ShortcutInfo.Builder(ctx, "editor")
        .setShortLabel(ctx.getString(R.string.editor_name))
        .setIcon(android.graphics.drawable.Icon.createWithResource(ctx, R.mipmap.ic_launcher))
        .setIntent(i).build(), null);
  }
}
