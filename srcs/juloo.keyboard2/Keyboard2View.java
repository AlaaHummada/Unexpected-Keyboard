package juloo.keyboard2;

import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.inputmethodservice.InputMethodService;
import android.os.Build.VERSION;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import java.util.Arrays;
import java.util.List;

public class Keyboard2View extends View
  implements View.OnTouchListener, Pointers.IPointerEventHandler
{
  private KeyboardData _keyboard;

  /** The key holding the shift key is used to set shift state from
      autocapitalisation. */
  private KeyboardData.Key _shift_key;

  /** Used to add fake pointers. */
  private KeyboardData.Key _compose_key;

  private Pointers _pointers;

  private Pointers.Modifiers _mods;

  private static int _currentWhat = 0;

  private Config _config;

  private float _keyWidth;
  private float _mainLabelSize;
  private float _subLabelSize;
  private float _marginRight;
  private float _marginLeft;
  private float _marginBottom;
  private int _insets_left = 0;
  private int _insets_right = 0;
  private int _insets_bottom = 0;

  private Theme _theme;
  private Theme.Computed _tc;

  private static RectF _tmpRect = new RectF();

  enum Vertical
  {
    TOP,
    CENTER,
    BOTTOM
  }

  public Keyboard2View(Context context, AttributeSet attrs)
  {
    super(context, attrs);
    _theme = new Theme(getContext(), attrs);
    _config = Config.globalConfig();
    _pointers = new Pointers(this, _config);
    refresh_navigation_bar(context);
    setOnTouchListener(this);
    int layout_id = (attrs == null) ? 0 :
      attrs.getAttributeResourceValue(null, "layout", 0);
    if (layout_id == 0)
      reset();
    else
      setKeyboard(KeyboardData.load(getResources(), layout_id));
  }

  private Window getParentWindow(Context context)
  {
    if (context instanceof InputMethodService)
      return ((InputMethodService)context).getWindow().getWindow();
    if (context instanceof ContextWrapper)
      return getParentWindow(((ContextWrapper)context).getBaseContext());
    return null;
  }

  public void refresh_navigation_bar(Context context)
  {
    if (VERSION.SDK_INT < 21)
      return;
    // The intermediate Window is a [Dialog].
    Window w = getParentWindow(context);
    w.setNavigationBarColor(_theme.colorNavBar);
    if (VERSION.SDK_INT < 26)
      return;
    int uiFlags = getSystemUiVisibility();
    if (_theme.isLightNavBar)
      uiFlags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
    else
      uiFlags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
    setSystemUiVisibility(uiFlags);
  }

  public void setKeyboard(KeyboardData kw)
  {
    _keyboard = kw;
    _shift_key = _keyboard.findKeyWithValue(KeyValue.SHIFT);
    _compose_key = _keyboard.findKeyWithValue(KeyValue.COMPOSE);
    KeyModifier.set_modmap(_keyboard.modmap);
    reset();
  }

  public void reset()
  {
    _mods = Pointers.Modifiers.EMPTY;
    _pointers.clear();
    requestLayout();
    invalidate();
  }

  void set_fake_ptr_latched(KeyboardData.Key key, KeyValue kv, boolean latched,
      boolean lock)
  {
    if (_keyboard == null || key == null)
      return;
    _pointers.set_fake_pointer_state(key, kv, latched, lock);
  }

  /** Called by auto-capitalisation. */
  public void set_shift_state(boolean latched, boolean lock)
  {
    set_fake_ptr_latched(_shift_key, KeyValue.SHIFT, latched, lock);
  }

  /** Called from [KeyEventHandler]. */
  /** One-shot key waiting for a target, drawn as activated. */
  private KeyValue _armed_key = null;

  public void set_armed_key(KeyValue kv)
  {
    _armed_key = kv;
    invalidate();
  }

  private boolean is_armed(KeyboardData.Key k)
  {
    if (_armed_key == null)
      return false;
    for (KeyValue v : k.keys)
      if (v != null && v.equals(_armed_key))
        return true;
    return false;
  }

  public void set_compose_pending(boolean pending)
  {
    set_fake_ptr_latched(_compose_key, KeyValue.COMPOSE, pending, false);
  }

  /** Called from [Keybard2.onUpdateSelection].  */
  public void set_selection_state(boolean selection_state)
  {
    if (_config.editor_config.selection_mode_enabled)
      set_fake_ptr_latched(KeyboardData.Key.EMPTY,
          KeyValue.SELECTION_MODE, selection_state, true);
  }

  public KeyValue modifyKey(KeyValue k, Pointers.Modifiers mods)
  {
    return KeyModifier.modify(k, mods);
  }

  public void onPointerDown(KeyValue k, boolean isSwipe)
  {
    if (_ghost != null)
      _ghost.cancel();
    if (!isSwipe)
      KeySounds.instance(getContext()).play(_config, k);
    updateFlags();
    _config.handler.key_down(k, isSwipe);
    invalidate();
    vibrate();
  }

  public void onPointerUp(KeyValue k, Pointers.Modifiers mods)
  {
    // [key_up] must be called before [updateFlags]. The latter might disable
    // flags.
    _config.handler.key_up(k, mods);
    updateFlags();
    invalidate();
  }

  public void onPointerHold(KeyValue k, Pointers.Modifiers mods,
      VibratorCompat.Mode vibration_mode)
  {
    _config.handler.key_up(k, mods);
    updateFlags();
    VibratorCompat.vibrate(this, _config, vibration_mode);
  }

  // One-handed mode: the keys are pushed to one side, the other side has a
  // button to swap sides and one to go back to the full width.

  private int _one_handed_px = 0;
  private final RectF _oh_swap = new RectF();
  private final RectF _oh_reset = new RectF();
  private int _oh_pointer = -1;
  private int _oh_action = 0; // 1: swap sides, 2: full width
  private final Paint _oh_bg = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint _oh_icon = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final android.graphics.Path _oh_path = new android.graphics.Path();

  /** Keep the keys at least 240dp or half the screen wide. */
  public float clamp_one_handed(float frac)
  {
    DisplayMetrics dm = getResources().getDisplayMetrics();
    float w = dm.widthPixels;
    float min_w = Math.max(240 * dm.density, w * 0.5f);
    float max = Math.max(0, (w - min_w) / w);
    return Math.max(-max, Math.min(frac, max));
  }

  int one_handed_px(int width)
  {
    return (int)(clamp_one_handed(_config.one_handed_frac) * width);
  }

  /** Move the keys to one side, live. Use [save_one_handed] to keep it. */
  public void set_one_handed(float frac)
  {
    _config.one_handed_frac = clamp_one_handed(frac);
    requestLayout();
    invalidate();
  }

  public void save_one_handed()
  {
    Config.globalPrefs().edit()
      .putFloat(_config.one_handed_key, _config.one_handed_frac).apply();
  }

  boolean in_one_handed_side(float x)
  {
    if (_one_handed_px > 0)
      return x < _one_handed_px;
    return x > getWidth() + _one_handed_px;
  }

  void layout_one_handed_buttons(int width, int height)
  {
    int oh = _one_handed_px;
    if (oh == 0)
      return;
    float left = (oh > 0) ? 0 : width + oh;
    float right = (oh > 0) ? oh : width;
    float d = getResources().getDisplayMetrics().density;
    float r = Math.min((right - left) * 0.32f, 24 * d);
    float cx = (left + right) / 2;
    _oh_swap.set(cx - r, height * 0.33f - r, cx + r, height * 0.33f + r);
    _oh_reset.set(cx - r, height * 0.67f - r, cx + r, height * 0.67f + r);
  }

  int one_handed_button_at(float x, float y)
  {
    float slop = 10 * getResources().getDisplayMetrics().density;
    if (inflated(_oh_swap, slop).contains(x, y)) return 1;
    if (inflated(_oh_reset, slop).contains(x, y)) return 2;
    return 0;
  }

  static RectF inflated(RectF r, float d)
  {
    return new RectF(r.left - d, r.top - d, r.right + d, r.bottom + d);
  }

  void one_handed_button_up(float x, float y)
  {
    int a = _oh_action;
    _oh_pointer = -1;
    _oh_action = 0;
    if (a == 0 || one_handed_button_at(x, y) != a)
      return; // Finger moved away: cancelled.
    vibrate();
    set_one_handed(a == 1 ? -_config.one_handed_frac : 0f);
    save_one_handed();
  }

  void drawOneHanded(Canvas canvas)
  {
    if (_one_handed_px == 0)
      return;
    _oh_bg.setColor(_theme.colorKey);
    _oh_bg.setAlpha(Math.max(_config.keyOpacity, 120));
    _oh_icon.setColor(_theme.labelColor);
    _oh_icon.setStyle(Paint.Style.STROKE);
    _oh_icon.setStrokeCap(Paint.Cap.ROUND);
    _oh_icon.setStrokeJoin(Paint.Join.ROUND);
    float r = _oh_swap.width() / 2;
    _oh_icon.setStrokeWidth(Math.max(2, r * 0.12f));
    canvas.drawCircle(_oh_swap.centerX(), _oh_swap.centerY(), r, _oh_bg);
    canvas.drawCircle(_oh_reset.centerX(), _oh_reset.centerY(), r, _oh_bg);
    float a = r * 0.45f, h = r * 0.2f;
    // Swap: an arrow each way
    float cx = _oh_swap.centerX(), cy = _oh_swap.centerY();
    _oh_path.reset();
    _oh_path.moveTo(cx - a, cy - h * 1.4f); _oh_path.lineTo(cx + a, cy - h * 1.4f);
    _oh_path.moveTo(cx + a - h, cy - h * 2.4f); _oh_path.lineTo(cx + a, cy - h * 1.4f);
    _oh_path.lineTo(cx + a - h, cy - h * 0.4f);
    _oh_path.moveTo(cx + a, cy + h * 1.4f); _oh_path.lineTo(cx - a, cy + h * 1.4f);
    _oh_path.moveTo(cx - a + h, cy + h * 0.4f); _oh_path.lineTo(cx - a, cy + h * 1.4f);
    _oh_path.lineTo(cx - a + h, cy + h * 2.4f);
    // Full width: arrows out to two bars
    cx = _oh_reset.centerX(); cy = _oh_reset.centerY();
    _oh_path.moveTo(cx - a, cy - h * 1.6f); _oh_path.lineTo(cx - a, cy + h * 1.6f);
    _oh_path.moveTo(cx + a, cy - h * 1.6f); _oh_path.lineTo(cx + a, cy + h * 1.6f);
    _oh_path.moveTo(cx - a + h * 0.8f, cy); _oh_path.lineTo(cx + a - h * 0.8f, cy);
    _oh_path.moveTo(cx - a + h * 1.8f, cy - h); _oh_path.lineTo(cx - a + h * 0.8f, cy);
    _oh_path.lineTo(cx - a + h * 1.8f, cy + h);
    _oh_path.moveTo(cx + a - h * 1.8f, cy - h); _oh_path.lineTo(cx + a - h * 0.8f, cy);
    _oh_path.lineTo(cx + a - h * 1.8f, cy + h);
    canvas.drawPath(_oh_path, _oh_icon);
  }

  // Trackpad mode, while the space bar is held.

  private boolean _trackpad = false;
  private float _trackpad_x, _trackpad_y;

  public void onTrackpadStart()
  {
    _trackpad = true;
    _trackpad_x = 0;
    _trackpad_y = 0;
    if (_ghost != null && _config.trackpad_ghost)
      _ghost.start();
    vibrate();
    invalidate();
  }

  /** Move the cursor one character per step sideways and one line per step
      up or down. Each step on one axis dampens what has built up on the
      other, so that a sideways drag that drifts a little doesn't jump to
      another line (and the other way around), while a real diagonal drag
      still moves on both axes. */
  public void onTrackpadMove(float dx, float dy)
  {
    if (!_trackpad)
      return;
    if (_ghost != null
        && _ghost.drag(dx * GHOST_SPEED, dy * GHOST_SPEED))
      return;
    float d = getResources().getDisplayMetrics().density;
    // Same sensitivity as sliding on the space bar.
    float step_x = Math.max(4 * d, _config.slide_step_px);
    float step_y = Math.max(20 * d, _tc.row_height * 0.6f);
    _trackpad_x += dx;
    _trackpad_y += dy;
    while (Math.abs(_trackpad_x) >= step_x)
    {
      int s = (_trackpad_x > 0) ? 1 : -1;
      _config.handler.trackpad_step(s, 0);
      _trackpad_x -= s * step_x;
      _trackpad_y *= TRACKPAD_DAMPING;
    }
    while (Math.abs(_trackpad_y) >= step_y)
    {
      int s = (_trackpad_y > 0) ? 1 : -1;
      _config.handler.trackpad_step(0, s);
      _trackpad_y -= s * step_y;
      _trackpad_x *= TRACKPAD_DAMPING;
    }
  }

  static final float TRACKPAD_DAMPING = 0.9f;

  /** Floating cursor of the trackpad. */
  private GhostCursorView _ghost = null;
  static final float GHOST_SPEED = 1.5f;

  void set_ghost_cursor(GhostCursorView g) { _ghost = g; }

  public void onTrackpadEnd()
  {
    _trackpad = false;
    if (_ghost != null)
      _ghost.end();
    invalidate();
  }

  // Layout picker, shown while the Fn key is held.

  public interface LayoutPickerCallback
  {
    public String[] layout_names();
    public int current_layout();
    public void select_layout(int i);
  }

  private LayoutPickerCallback _picker_cb = null;
  private String[] _picker_items = null;
  private RectF[] _picker_rects = null;
  private RectF _picker_panel = new RectF();
  private int _picker_sel = -1;
  private int _picker_current = -1;
  private float _picker_start_x, _picker_start_y;
  private boolean _picker_moved = false;
  private final Paint _picker_bg = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint _picker_hl = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint _picker_border = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint _picker_text = new Paint(Paint.ANTI_ALIAS_FLAG);

  public void set_layout_picker(LayoutPickerCallback cb)
  {
    _picker_cb = cb;
  }

  public boolean onPickerStart(float x, float y)
  {
    if (_picker_cb == null || _tc == null)
      return false;
    String[] names = _picker_cb.layout_names();
    if (names == null || names.length < 2)
      return false;
    int n = names.length;
    // Prefer a single column: shrink the items a bit to fit above the finger.
    float fit = (y - _tc.row_height * 0.8f) / n;
    float item_h = Math.max(_tc.row_height * 0.55f,
        Math.min(_tc.row_height * 0.85f, fit));
    float pad = item_h * 0.15f;
    _picker_text.setTextSize(item_h * 0.42f);
    _picker_text.setTextAlign(Paint.Align.CENTER);
    float max_w = 0;
    for (String s : names)
      max_w = Math.max(max_w, _picker_text.measureText("✓ " + s));
    float item_w = Math.max(max_w + item_h, getWidth() * 0.3f);
    // Fit above the finger, using several columns if needed.
    float avail = Math.max(item_h, y - item_h * 0.7f - pad * 2);
    int rows = Math.max(1, Math.min(n, (int)(avail / item_h)));
    int cols = (n + rows - 1) / rows;
    rows = (n + cols - 1) / cols;
    item_w = Math.min(item_w, (getWidth() - pad * 2) / cols);
    float w = item_w * cols + pad * 2;
    float h = item_h * rows + pad * 2;
    float left = Math.max(0, Math.min(x - w / 2, getWidth() - w));
    float bottom = y - item_h * 0.7f;
    float top = Math.max(0, bottom - h);
    _picker_panel.set(left, top, left + w, top + h);
    _picker_rects = new RectF[n];
    for (int i = 0; i < n; i++)
    {
      // Fill columns from the bottom up, nearest to the finger first.
      int c = i / rows, r = rows - 1 - (i % rows);
      float l = left + pad + c * item_w, t = top + pad + r * item_h;
      _picker_rects[i] = new RectF(l, t, l + item_w, t + item_h);
    }
    _picker_items = names;
    _picker_current = _picker_cb.current_layout();
    _picker_sel = _picker_current;
    _picker_start_x = x;
    _picker_start_y = y;
    _picker_moved = false;
    _picker_bg.setColor(_theme.colorKey);
    _picker_bg.setAlpha(255);
    _picker_hl.setColor(_theme.colorKeyActivated);
    _picker_hl.setAlpha(255);
    _picker_border.setColor(_theme.labelColor);
    _picker_border.setAlpha(60);
    _picker_border.setStyle(Paint.Style.STROKE);
    _picker_border.setStrokeWidth(Math.max(1, item_h * 0.02f));
    vibrate();
    invalidate();
    return true;
  }

  public void onPickerMove(float x, float y)
  {
    if (_picker_items == null)
      return;
    if (!_picker_moved)
    {
      if (Math.abs(x - _picker_start_x) + Math.abs(y - _picker_start_y)
          < _config.swipe_dist_px)
        return;
      _picker_moved = true;
    }
    RectF p = _picker_panel;
    float item_h = _picker_rects[0].height();
    int sel = -1;
    // Finger far outside the list cancels; otherwise the nearest item wins.
    if (x >= p.left - item_h && x <= p.right + item_h && y >= p.top - item_h)
    {
      float cx = Math.max(p.left + 1, Math.min(x, p.right - 1));
      float cy = Math.max(p.top + 1, Math.min(y, p.bottom - 1));
      float best = Float.MAX_VALUE;
      for (int i = 0; i < _picker_rects.length; i++)
      {
        RectF r = _picker_rects[i];
        float dx = Math.max(0, Math.max(r.left - cx, cx - r.right));
        float dy = Math.max(0, Math.max(r.top - cy, cy - r.bottom));
        float d = dx * dx + dy * dy;
        if (d < best) { best = d; sel = i; }
      }
    }
    if (sel != _picker_sel)
    {
      _picker_sel = sel;
      if (sel >= 0)
        vibrate();
      invalidate();
    }
  }

  public void onPickerEnd(boolean commit)
  {
    int sel = _picker_sel;
    _picker_items = null;
    _picker_rects = null;
    _picker_sel = -1;
    invalidate();
    if (commit && sel >= 0 && sel != _picker_current && _picker_cb != null)
      _picker_cb.select_layout(sel);
  }

  private void drawLayoutPicker(Canvas canvas)
  {
    if (_picker_items == null)
      return;
    float r = _picker_rects[0].height() * 0.25f;
    canvas.drawRoundRect(_picker_panel, r, r, _picker_bg);
    canvas.drawRoundRect(_picker_panel, r, r, _picker_border);
    Paint.FontMetrics fm = _picker_text.getFontMetrics();
    for (int i = 0; i < _picker_items.length; i++)
    {
      RectF rect = _picker_rects[i];
      boolean hl = (i == _picker_sel);
      if (hl)
        canvas.drawRoundRect(rect, r, r, _picker_hl);
      _picker_text.setColor(hl ? _theme.activatedColor : _theme.labelColor);
      String label = (i == _picker_current ? "✓ " : "") + _picker_items[i];
      float ty = rect.centerY() - (fm.ascent + fm.descent) / 2;
      canvas.drawText(label, rect.centerX(), ty, _picker_text);
    }
  }

  public void onPointerFlagsChanged(boolean shouldVibrate)
  {
    updateFlags();
    invalidate();
    if (shouldVibrate)
      vibrate();
  }

  private void updateFlags()
  {
    _mods = _pointers.getModifiers();
    _config.handler.mods_changed(_mods);
  }

  @Override
  public boolean onTouch(View v, MotionEvent event)
  {
    int p;
    switch (event.getActionMasked())
    {
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_POINTER_UP:
      {
        int ui = event.getActionIndex();
        int pid = event.getPointerId(ui);
        if (pid == _oh_pointer)
          one_handed_button_up(event.getX(ui), event.getY(ui));
        else
          _pointers.onTouchUp(pid);
        break;
      }
      case MotionEvent.ACTION_DOWN:
      case MotionEvent.ACTION_POINTER_DOWN:
        p = event.getActionIndex();
        float tx = event.getX(p);
        float ty = event.getY(p);
        // Empty side of the one-handed keyboard: its buttons.
        if (_one_handed_px != 0 && in_one_handed_side(tx))
        {
          int a = one_handed_button_at(tx, ty);
          if (a != 0 && _oh_pointer < 0)
          {
            _oh_pointer = event.getPointerId(p);
            _oh_action = a;
          }
          break;
        }
        KeyboardData.Key key = getKeyAtPosition(tx, ty);
        if (key != null)
          _pointers.onTouchDown(tx, ty, event.getPointerId(p), key);
        break;
      case MotionEvent.ACTION_MOVE:
        for (p = 0; p < event.getPointerCount(); p++)
          _pointers.onTouchMove(event.getX(p), event.getY(p), event.getPointerId(p));
        break;
      case MotionEvent.ACTION_CANCEL:
        _oh_pointer = -1;
        _pointers.onTouchCancel();
        break;
      default:
        return (false);
    }
    return (true);
  }

  private KeyboardData.Row getRowAtPosition(float ty)
  {
    float y = _config.marginTop;
    if (ty < y)
      return null;
    for (KeyboardData.Row row : _keyboard.rows)
    {
      y += (row.shift + row.height) * _tc.row_height;
      if (ty < y)
        return row;
    }
    return null;
  }

  private KeyboardData.Key getKeyAtPosition(float tx, float ty)
  {
    KeyboardData.Row row = getRowAtPosition(ty);
    float x = _marginLeft;
    if (row == null || tx < x)
      return null;
    for (KeyboardData.Key key : row.keys)
    {
      float xLeft = x + key.shift * _keyWidth;
      float xRight = xLeft + key.width * _keyWidth;
      if (tx < xLeft)
        return null;
      if (tx < xRight)
        return key;
      x = xRight;
    }
    return null;
  }

  private void vibrate()
  {
    VibratorCompat.vibrate(this, _config, VibratorCompat.Mode.TAP);
  }

  @Override
  public void onMeasure(int wSpec, int hSpec)
  {
    DisplayMetrics dm = getContext().getResources().getDisplayMetrics();
    int width;
    if (_config.floating_keyboard)
    {
      width = _config.floating_width;
    }
    else
    {
      width = dm.widthPixels;
    }
    // System bar insets don't apply to the floating keyboard: they only add
    // an empty gap.
    boolean fl = _config.floating_keyboard;
    int oh = fl ? 0 : one_handed_px(width);
    _one_handed_px = oh;
    _marginLeft = Math.max(_config.horizontal_margin, fl ? 0 : _insets_left)
      + Math.max(0, oh);
    _marginRight = Math.max(_config.horizontal_margin, fl ? 0 : _insets_right)
      + Math.max(0, -oh);
    _marginBottom = _config.margin_bottom + (fl ? 0 : _insets_bottom);
    _keyWidth = (width - _marginLeft - _marginRight) / _keyboard.keysWidth;
    _tc = new Theme.Computed(_theme, _config, _keyWidth, _keyboard);
    // Compute the size of labels based on the width or the height of keys. The
    // margin around keys is taken into account. Keys normal aspect ratio is
    // assumed to be 3/2 for a 10 columns layout. It's generally more, the
    // width computation is useful when the keyboard is unusually high.
    float labelBaseSize = Math.min(
        _tc.row_height - _tc.vertical_margin,
        ((width - Math.abs(oh)) / 10 - _tc.horizontal_margin) * 3/2
        ) * _config.characterSize;
    _mainLabelSize = labelBaseSize * _config.labelTextSize;
    _subLabelSize = labelBaseSize * _config.sublabelTextSize * _config.sublabel_scale;
    int height =
      (int)(_tc.row_height * _keyboard.keysHeight
          + _config.marginTop + _marginBottom);
    setMeasuredDimension(width, height);
    layout_one_handed_buttons(width, height);
  }

  Rect _cached_exclusion_rect = new Rect();
  List<Rect> _cached_exclusion_rects = Arrays.asList(_cached_exclusion_rect);
  @Override
  public void onLayout(boolean changed, int left, int top, int right, int bottom)
  {
    if (!changed)
      return;
    // Since SDK 30, this is done automatically:
    // https://android.googlesource.com/platform/frameworks/base/+/android11-release/core/java/android/inputmethodservice/InputMethodService.java#852
    if (VERSION.SDK_INT == 29)
    {
      // Disable the back-gesture on the keyboard area
      _cached_exclusion_rect.set(
          left + (int)_marginLeft,
          top + (int)_config.marginTop,
          right - (int)_marginRight,
          bottom - (int)_marginBottom);
      setSystemGestureExclusionRects(_cached_exclusion_rects);
    }
  }

  @Override
  public WindowInsets onApplyWindowInsets(WindowInsets wi)
  {
    // LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS is set in [Keyboard2#updateSoftInputWindowLayoutParams] for SDK_INT >= 35.
    if (VERSION.SDK_INT < 35)
      return wi;
    int insets_types =
      WindowInsets.Type.systemBars()
      | WindowInsets.Type.displayCutout();
    Insets insets = wi.getInsets(insets_types);
    _insets_left = insets.left;
    _insets_right = insets.right;
    _insets_bottom = insets.bottom;
    return WindowInsets.CONSUMED;
  }

  /** Horizontal and vertical position of the 9 indexes. */
  static final Paint.Align[] LABEL_POSITION_H = new Paint.Align[]{
    Paint.Align.CENTER, Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.LEFT,
    Paint.Align.RIGHT, Paint.Align.LEFT, Paint.Align.RIGHT,
    Paint.Align.CENTER, Paint.Align.CENTER
  };

  static final Vertical[] LABEL_POSITION_V = new Vertical[]{
    Vertical.CENTER, Vertical.TOP, Vertical.TOP, Vertical.BOTTOM,
    Vertical.BOTTOM, Vertical.CENTER, Vertical.CENTER, Vertical.TOP,
    Vertical.BOTTOM
  };

  @Override
  protected void onDraw(Canvas canvas)
  {
    if (_tc.keyboard_background_paint != null)
    {
      canvas.drawRect(
              0,
              0,
              getWidth(),
              getHeight(),
              _tc.keyboard_background_paint);
    }

    float y = _tc.margin_top;
    for (KeyboardData.Row row : _keyboard.rows)
    {
      y += row.shift * _tc.row_height;
      float x = _marginLeft + _tc.margin_left;
      float keyH = row.height * _tc.row_height - _tc.vertical_margin;
      for (KeyboardData.Key k : row.keys)
      {
        x += k.shift * _keyWidth;
        float keyW = _keyWidth * k.width - _tc.horizontal_margin;
        boolean isKeyDown = _pointers.isKeyDown(k) || is_armed(k);
        Theme.Computed.Key tc_key;
        if (isKeyDown)
          tc_key = _tc.key_activated;
        else
          switch (k.role)
          {
            case Action: tc_key = _tc.key_action; break;
            case Space_bar: tc_key = _tc.key_space_bar; break;
            case Suggestion: tc_key = _tc.key_suggestion; break;
            default:
            case Normal: tc_key = _tc.key; break;
          }
        drawKeyFrame(canvas, x, y, keyW, keyH, tc_key);
        if (_trackpad) // Blank keys, like a trackpad
        {
          x += _keyWidth * k.width;
          continue;
        }
        if (k.keys[0] != null)
          drawLabel(canvas, k.keys[0], keyW / 2f + x, y, keyW, keyH, isKeyDown, tc_key);
        for (int i = 1; i < 9; i++)
        {
          if (k.keys[i] != null)
            drawSubLabel(canvas, k.keys[i], x, y, keyW, keyH, i, isKeyDown, tc_key);
        }
        drawIndication(canvas, k, x, y, keyW, keyH, _tc);
        x += _keyWidth * k.width;
      }
      y += row.height * _tc.row_height;
    }
    drawOneHanded(canvas);
    drawLayoutPicker(canvas);
  }

  @Override
  public void onDetachedFromWindow()
  {
    super.onDetachedFromWindow();
  }

  /** Draw borders and background of the key. */
  void drawKeyFrame(Canvas canvas, float x, float y, float keyW, float keyH,
      Theme.Computed.Key tc)
  {
    float r = tc.border_radius;
    float w = tc.border_width;
    float padding = w / 2.f;
    _tmpRect.set(x + padding, y + padding, x + keyW - padding, y + keyH - padding);
    canvas.drawRoundRect(_tmpRect, r, r, tc.bg_paint);
    if (w > 0.f)
    {
      float overlap = r - r * 0.85f + w; // sin(45°)
      drawBorder(canvas, x, y, x + overlap, y + keyH, tc.border_left_paint, tc);
      drawBorder(canvas, x + keyW - overlap, y, x + keyW, y + keyH, tc.border_right_paint, tc);
      drawBorder(canvas, x, y, x + keyW, y + overlap, tc.border_top_paint, tc);
      drawBorder(canvas, x, y + keyH - overlap, x + keyW, y + keyH, tc.border_bottom_paint, tc);
    }
  }

  /** Clip to draw a border at a time. This allows to call [drawRoundRect]
      several time with the same parameters but a different Paint. */
  void drawBorder(Canvas canvas, float clipl, float clipt, float clipr,
      float clipb, Paint paint, Theme.Computed.Key tc)
  {
    float r = tc.border_radius;
    canvas.save();
    canvas.clipRect(clipl, clipt, clipr, clipb);
    canvas.drawRoundRect(_tmpRect, r, r, paint);
    canvas.restore();
  }

  private int labelColor(KeyValue k, boolean isKeyDown, boolean sublabel)
  {
    if (isKeyDown)
    {
      int flags = _pointers.getKeyFlags(k);
      if (flags != -1)
      {
        if ((flags & Pointers.FLAG_P_LOCKED) != 0)
          return _theme.lockedColor;
        return _theme.activatedColor;
      }
      return _theme.pressedColor;
    }
    if (k.hasFlagsAny(KeyValue.FLAG_SECONDARY | KeyValue.FLAG_GREYED))
    {
      if (k.hasFlagsAny(KeyValue.FLAG_GREYED))
        return _theme.greyedLabelColor;
      return _theme.secondaryLabelColor;
    }
    return sublabel ? _theme.subLabelColor : _theme.labelColor;
  }

  /** Font of the letters, [null] for the default. Used by the calligraphy
      panel. */
  private android.graphics.Typeface _label_font = null;

  void set_label_font(android.graphics.Typeface font)
  {
    _label_font = font;
    invalidate();
  }

  private void set_label_typeface(Paint p, KeyValue kv)
  {
    if (kv.hasFlagsAny(KeyValue.FLAG_KEY_FONT))
      return;
    boolean letter = kv.getKind() == KeyValue.Kind.Char
      || kv.getKind() == KeyValue.Kind.String;
    android.graphics.Typeface t = letter ? _label_font : null;
    if (p.getTypeface() != t)
      p.setTypeface(t);
  }

  /** Letters of ancient scripts can be much wider than others: make them
      smaller when they are wider than [max]. */
  private static void fit_wide_letter(Paint p, String label, float max)
  {
    if (label.length() == 0)
      return;
    char c = label.charAt(0);
    // Also Arabic phrases that are a single character
    if (!Character.isHighSurrogate(c) && !(c >= '\uFDF0' && c <= '\uFDFF'))
      return;
    float w = p.measureText(label);
    if (w > max)
      p.setTextSize(p.getTextSize() * max / w);
  }

  private void drawLabel(Canvas canvas, KeyValue kv, float x, float y,
      float keyW, float keyH, boolean isKeyDown, Theme.Computed.Key tc)
  {
    kv = modifyKey(kv, _mods);
    if (kv == null)
      return;
    float textSize = scaleTextSize(kv, true);
    Paint p = tc.label_paint(kv.hasFlagsAny(KeyValue.FLAG_KEY_FONT), labelColor(kv, isKeyDown, false), textSize);
    set_label_typeface(p, kv);
    fit_wide_letter(p, kv.getString(), keyW * 0.5f);
    canvas.drawText(kv.getString(), x, (keyH - p.ascent() - p.descent()) / 2f + y, p);
  }

  private void drawSubLabel(Canvas canvas, KeyValue kv, float x, float y,
      float keyW, float keyH, int sub_index, boolean isKeyDown,
      Theme.Computed.Key tc)
  {
    Paint.Align a = LABEL_POSITION_H[sub_index];
    Vertical v = LABEL_POSITION_V[sub_index];
    kv = modifyKey(kv, _mods);
    if (kv == null)
      return;
    float textSize = scaleTextSize(kv, false);
    Paint p = tc.sublabel_paint(kv.hasFlagsAny(KeyValue.FLAG_KEY_FONT), labelColor(kv, isKeyDown, true), textSize, a);
    String label = kv.getString();
    set_label_typeface(p, kv);
    fit_wide_letter(p, label, keyW * 0.29f);
    float subPadding = _config.keyPadding;
    if (v == Vertical.CENTER)
      y += (keyH - p.ascent() - p.descent()) / 2f;
    else
      y += (v == Vertical.TOP) ? subPadding - p.ascent() : keyH - subPadding - p.descent();
    if (a == Paint.Align.CENTER)
      x += keyW / 2f;
    else
      x += (a == Paint.Align.LEFT) ? subPadding : keyW - subPadding;
    int label_len = label.length();
    // Limit the label of string keys to 3 characters
    if (label_len > 3 && kv.getKind() == KeyValue.Kind.String
        && !Character.isHighSurrogate(label.charAt(0)))
      label_len = 3;
    canvas.drawText(label, 0, label_len, x, y, p);
  }

  private void drawIndication(Canvas canvas, KeyboardData.Key k, float x,
      float y, float keyW, float keyH, Theme.Computed tc)
  {
    if (k.indication == null || k.indication.equals(""))
      return;
    Paint p = tc.indication_paint;
    p.setTextSize(_subLabelSize);
    // Leave room for the labels in the bottom corners
    boolean left = k.keys[3] != null, right = k.keys[4] != null;
    float max = keyW * ((left && right) ? 0.34f : (left || right) ? 0.5f : 0.92f);
    float w = p.measureText(k.indication);
    if (w > max)
      p.setTextSize(_subLabelSize * Math.max(max / w, 0.6f));
    float cx = keyW * ((left == right) ? 0.5f : left ? 0.62f : 0.36f);
    canvas.drawText(k.indication, 0, k.indication.length(),
        x + cx, (keyH - p.ascent() - p.descent()) * 4/5 + y, p);
  }

  private float scaleTextSize(KeyValue k, boolean main_label)
  {
    float smaller_font = k.hasFlagsAny(KeyValue.FLAG_SMALLER_FONT) ? 0.75f : 1.f;
    float label_size = main_label ? _mainLabelSize : _subLabelSize;
    return label_size * smaller_font;
  }
}
