package juloo.keyboard2.designer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build.VERSION;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import juloo.keyboard2.KeyValue;

/** The keyboard being designed. Tap a key to select it, hold it and drag to
    move it, drag the handle of the selected key to change its width. */
final class CanvasView extends View
{
  interface Listener
  {
    void on_select(int row, int col);
    /** Called once before the model is modified by a gesture. */
    void on_before_change();
    /** The model was modified. */
    void on_changed();
    void on_standard_row_tapped();
  }

  final Style _s;
  final Listener _l;
  LayoutModel _m;
  /** Shown at the bottom when the layout uses the standard bottom row. */
  final LayoutModel.Row _standard_row;
  int _row = 0, _col = 0;

  /** Pixels per unit of key width and height. */
  float _ux, _uy;
  /** Set during a resize, to keep the scale steady under the finger. */
  float _frozen_ux = 0f;
  final float _pad_x, _pad_y, _gap, _touch_slop;

  static final int IDLE = 0, PRESSED = 1, DRAGGING = 2, HANDLE = 3, RESIZING = 4;
  int _state = IDLE;
  float _down_x, _down_y, _x, _y;
  int _down_row, _down_col;
  float _start_width;
  /** Drop target while dragging. [_drop_col] is -1 for a new row. */
  int _drop_row = -1, _drop_col = -1;

  final Runnable _long_press = new Runnable() {
    public void run()
    {
      if (_state != PRESSED || _down_row < 0)
        return;
      _state = DRAGGING;
      select(_down_row, _down_col);
      performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
      getParent().requestDisallowInterceptTouchEvent(true);
      update_drop();
      invalidate();
    }
  };

  CanvasView(Context ctx, Style s, LayoutModel m, LayoutModel.Row standard_row, Listener l)
  {
    super(ctx);
    _s = s;
    _m = m;
    _standard_row = standard_row;
    _l = l;
    _pad_x = s.dp(14); // Keeps the handle away from the edge of the screen
    _pad_y = s.dp(10);
    _gap = s.density * 1.5f;
    _touch_slop = ViewConfiguration.get(ctx).getScaledTouchSlop();
    setHapticFeedbackEnabled(true);
  }

  void set_model(LayoutModel m)
  {
    _m = m;
    select(_row, _col);
    refresh();
  }

  /** The model was modified. */
  void refresh()
  {
    clamp_selection();
    requestLayout();
    invalidate();
  }

  void select(int r, int c)
  {
    _row = r;
    _col = c;
    clamp_selection();
    _l.on_select(_row, _col);
    invalidate();
  }

  private void clamp_selection()
  {
    _row = Math.max(0, Math.min(_row, _m.rows.size() - 1));
    _col = Math.max(0, Math.min(_col, _m.rows.get(_row).keys.size() - 1));
  }

  @Override
  protected void onMeasure(int wSpec, int hSpec)
  {
    int w = MeasureSpec.getSize(wSpec);
    update_scale(w);
    float h = 0f;
    for (LayoutModel.Row r : _m.rows)
      h += (r.height + r.shift) * _uy;
    if (_m.bottom_row)
      h += _standard_row.height * _uy;
    setMeasuredDimension(w, (int)(h + 2 * _pad_y));
  }

  private void update_scale(int w)
  {
    _ux = (_frozen_ux > 0f) ? _frozen_ux : (w - 2 * _pad_x) / _m.keys_width();
    _uy = _s.dp(54);
  }

  float row_top(int r)
  {
    float y = _pad_y;
    for (int i = 0; i < r; i++)
      y += (_m.rows.get(i).height + _m.rows.get(i).shift) * _uy;
    return y;
  }

  /** Area of a key, including the space between keys. */
  RectF key_rect(int r, int c)
  {
    LayoutModel.Row row = _m.rows.get(r);
    float x = _pad_x;
    for (int i = 0; i < c; i++)
      x += (row.keys.get(i).width + row.keys.get(i).shift) * _ux;
    LayoutModel.Key k = row.keys.get(c);
    x += k.shift * _ux;
    float y = row_top(r) + row.shift * _uy;
    return new RectF(x, y, x + k.width * _ux, y + row.height * _uy);
  }

  RectF handle_rect()
  {
    RectF k = key_rect(_row, _col);
    float w = _s.dp(6), h = Math.min(_s.dp(26), k.height() * 0.6f);
    return new RectF(k.right - w / 2, k.centerY() - h / 2, k.right + w / 2,
        k.centerY() + h / 2);
  }

  @Override
  protected void onDraw(Canvas canvas)
  {
    for (int r = 0; r < _m.rows.size(); r++)
      for (int c = 0; c < _m.rows.get(r).keys.size(); c++)
      {
        boolean dragged = (_state == DRAGGING && r == _row && c == _col);
        draw_key(canvas, key_rect(r, c), _m.rows.get(r).keys.get(c),
            r == _row && c == _col, dragged ? 0.35f : 1f, false);
      }
    if (_m.bottom_row)
      draw_standard_row(canvas);
    if (_state == DRAGGING)
      draw_drag(canvas);
    else
    {
      RectF h = handle_rect();
      _s.fill(canvas, h, _s.dp(3), _s.accent);
      _s.outline(canvas, h, _s.dp(3), _s.bg, _s.density * 1.5f);
    }
  }

  private void draw_standard_row(Canvas canvas)
  {
    float y = row_top(_m.rows.size());
    float scale = _m.keys_width() / _standard_row.width();
    float x = _pad_x;
    for (LayoutModel.Key k : _standard_row.keys)
    {
      x += k.shift * scale * _ux;
      float w = k.width * scale * _ux;
      draw_key(canvas, new RectF(x, y, x + w, y + _standard_row.height * _uy),
          k, false, 1f, true);
      x += w;
    }
  }

  static final float[][] LABEL_POS = new float[][]{
    { .5f, .5f }, { 0f, 0f }, { 1f, 0f }, { 0f, 1f }, { 1f, 1f },
    { 0f, .5f }, { 1f, .5f }, { .5f, 0f }, { .5f, 1f }
  };

  private void draw_key(Canvas canvas, RectF area, LayoutModel.Key k,
      boolean selected, float alpha, boolean ghost)
  {
    RectF r = new RectF(area);
    r.inset(_gap, _gap);
    if (r.width() <= 0 || r.height() <= 0)
      return;
    float radius = Math.min(_s.dp(7), r.width() / 4);
    int color = ghost ? _s.key_ghost : (k.role == null || k.role.equals("normal"))
      ? _s.key : _s.key_action;
    _s.fill(canvas, r, radius, fade(color, alpha));
    float main = Math.min(r.height() * 0.38f, _s.dp(20));
    float small = Math.min(r.height() * 0.2f, _s.dp(10.5f));
    float ix = small * 0.75f, iy = small * 0.8f;
    boolean narrow = r.width() < _s.dp(30);
    for (int i = 0; i < 9; i++)
    {
      if (k.v[i] == null)
        continue;
      boolean loc = k.v[i].startsWith("loc ");
      KeyValue kv = KeyValue.getKeyByName(LayoutModel.strip_loc(k.v[i]));
      int text = ghost ? _s.sub : (i == 0 ? _s.text : _s.sub);
      if (loc)
        text = fade(text, 0.45f);
      float cx = r.left + ix + (r.width() - 2 * ix) * LABEL_POS[i][0];
      float cy = r.top + iy + (r.height() - 2 * iy) * LABEL_POS[i][1];
      float max = (i == 0) ? r.width() * (narrow ? .9f : .62f) : r.width() * .34f;
      // Long labels near a side must not cross it
      if (i != 0)
      {
        float half = Math.min(max, small * kv.getString().length() * .6f) / 2;
        cx = Math.max(r.left + half + 2, Math.min(cx, r.right - half - 2));
      }
      _s.symbol(canvas, kv, cx, cy, i == 0 ? main : small, max, fade(text, alpha));
    }
    if (selected)
      _s.outline(canvas, r, radius, _s.accent, _s.density * 2.5f);
  }

  static int fade(int color, float alpha)
  {
    return (color & 0xFFFFFF) | ((int)((color >>> 24) * alpha) << 24);
  }

  private void draw_drag(Canvas canvas)
  {
    // Insertion mark
    if (_drop_row >= 0)
    {
      float t = _s.dp(2);
      RectF mark;
      if (_drop_col < 0)
      {
        float y = row_top(_drop_row);
        mark = new RectF(_pad_x, y - t, getWidth() - _pad_x, y + t);
      }
      else
      {
        int n = _m.rows.get(_drop_row).keys.size();
        RectF k = key_rect(_drop_row, Math.min(_drop_col, n - 1));
        float x = (_drop_col < n) ? k.left : k.right;
        mark = new RectF(x - t, k.top, x + t, k.bottom);
      }
      _s.fill(canvas, mark, t, _s.accent);
    }
    // The key follows the finger, a bit above it
    RectF k = key_rect(_row, _col);
    k.offset(_x - _down_x, _y - _down_y - _s.dp(8));
    draw_key(canvas, k, _m.rows.get(_row).keys.get(_col), true, 0.9f, false);
  }

  /** Find where the dragged key would be inserted. */
  private void update_drop()
  {
    int n = _m.rows.size();
    float top = row_top(0), bottom = row_top(n);
    boolean alone = _m.rows.get(_row).keys.size() == 1;
    _drop_col = -1;
    if (_y < top - _s.dp(2)) { _drop_row = alone ? -1 : 0; return; }
    if (_y > bottom + _s.dp(6)) { _drop_row = alone ? -1 : n; return; }
    int r = 0;
    while (r < n - 1 && _y >= row_top(r + 1))
      r++;
    _drop_row = r;
    int cn = _m.rows.get(r).keys.size();
    _drop_col = cn;
    for (int c = 0; c < cn; c++)
      if (_x < key_rect(r, c).centerX()) { _drop_col = c; break; }
  }

  @Override
  public boolean onTouchEvent(MotionEvent ev)
  {
    _x = ev.getX();
    _y = ev.getY();
    switch (ev.getActionMasked())
    {
      case MotionEvent.ACTION_DOWN:
      {
        _down_x = _x;
        _down_y = _y;
        find_key(_x, _y);
        RectF h = handle_rect();
        h.inset(-_s.dp(12), -_s.dp(10));
        _state = h.contains(_x, _y) ? HANDLE : PRESSED;
        if (_state == HANDLE)
          getParent().requestDisallowInterceptTouchEvent(true);
        else
          postDelayed(_long_press, 300);
        return true;
      }
      case MotionEvent.ACTION_MOVE:
        switch (_state)
        {
          case PRESSED:
            if (Math.hypot(_x - _down_x, _y - _down_y) > _touch_slop)
              cancel(); // Let the page scroll
            break;
          case DRAGGING:
            update_drop();
            invalidate();
            break;
          case HANDLE:
            if (Math.abs(_x - _down_x) <= _touch_slop)
              break;
            _state = RESIZING;
            _frozen_ux = _ux;
            _start_width = _m.rows.get(_row).keys.get(_col).width;
            _l.on_before_change();
            // Fallthrough
          case RESIZING:
            float w = _start_width + (_x - _down_x) / _ux;
            _m.rows.get(_row).keys.get(_col).width = snap(w);
            refresh();
            _l.on_changed();
            break;
        }
        return true;
      case MotionEvent.ACTION_UP:
      {
        int st = _state;
        cancel();
        if (st == PRESSED || st == HANDLE)
        {
          if (_down_row >= 0)
            select(_down_row, _down_col);
          else if (_m.bottom_row && _y > row_top(_m.rows.size()))
            _l.on_standard_row_tapped();
          performClick();
        }
        else if (st == DRAGGING && _drop_row >= 0
            && !(_drop_col >= 0 && _drop_row == _row
              && (_drop_col == _col || _drop_col == _col + 1)))
        {
          _l.on_before_change();
          int[] p = (_drop_col < 0) ? _m.move_key_to_new_row(_row, _col, _drop_row)
            : _m.move_key(_row, _col, _drop_row, _drop_col);
          select(p[0], p[1]);
          refresh();
          _l.on_changed();
        }
        return true;
      }
      case MotionEvent.ACTION_CANCEL:
        cancel();
        return true;
    }
    return false;
  }

  @Override
  public boolean performClick()
  {
    return super.performClick();
  }

  private void cancel()
  {
    removeCallbacks(_long_press);
    _state = IDLE;
    if (_frozen_ux > 0f)
    {
      _frozen_ux = 0f;
      requestLayout();
    }
    invalidate();
  }

  /** Widths move by steps of a twentieth of a key. */
  static float snap(float w)
  {
    w = Math.round(w * 20f) / 20f;
    return Math.max(LayoutModel.MIN_WIDTH, Math.min(w, LayoutModel.MAX_WIDTH));
  }

  private void find_key(float x, float y)
  {
    _down_row = -1;
    _down_col = -1;
    for (int r = 0; r < _m.rows.size(); r++)
      for (int c = 0; c < _m.rows.get(r).keys.size(); c++)
        if (key_rect(r, c).contains(x, y))
        {
          _down_row = r;
          _down_col = c;
          return;
        }
  }

  /** Keep the system's back gesture away from the resize handle. */
  @Override
  protected void onLayout(boolean changed, int l, int t, int r, int b)
  {
    super.onLayout(changed, l, t, r, b);
    if (VERSION.SDK_INT < 29)
      return;
    RectF h = handle_rect();
    h.inset(-_s.dp(14), -_s.dp(10));
    List<Rect> ex = new ArrayList<Rect>(Collections.singletonList(
          new Rect((int)h.left, (int)h.top, (int)h.right, (int)h.bottom)));
    setSystemGestureExclusionRects(ex);
  }
}
