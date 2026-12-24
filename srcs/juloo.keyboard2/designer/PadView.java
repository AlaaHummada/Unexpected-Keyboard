package juloo.keyboard2.designer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import juloo.keyboard2.KeyValue;

/** The 9 positions of the selected key, enlarged. Tap one to choose what it
    does, hold and drag it onto another one to swap them. */
final class PadView extends View
{
  interface Listener
  {
    void on_pick(int dir);
    void on_swap(int a, int b);
  }

  /** Position on the grid, row by row, to index in the key. */
  static final int[] GRID = new int[]{ 1, 7, 2, 5, 0, 6, 3, 8, 4 };
  static final String[] ARROWS =
    new String[]{ "", "↖", "↗", "↙", "↘", "←", "→", "↑", "↓" };

  final Style _s;
  final Listener _l;
  LayoutModel.Key _k;
  int _down = -1, _over = -1;
  boolean _dragging = false;
  float _down_x, _down_y, _x, _y;

  final Runnable _long_press = new Runnable() {
    public void run()
    {
      if (_down < 0 || _k.v[_down] == null)
        return;
      _dragging = true;
      _over = _down;
      performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
      getParent().requestDisallowInterceptTouchEvent(true);
      invalidate();
    }
  };

  PadView(Context ctx, Style s, Listener l)
  {
    super(ctx);
    _s = s;
    _l = l;
  }

  void set_key(LayoutModel.Key k)
  {
    _k = k;
    invalidate();
  }

  @Override
  protected void onMeasure(int wSpec, int hSpec)
  {
    int w = Math.min(MeasureSpec.getSize(wSpec), _s.dp(420));
    setMeasuredDimension(w, _s.dp(3 * 54));
  }

  RectF cell(int grid_index)
  {
    float w = getWidth() / 3f, h = getHeight() / 3f;
    float x = (grid_index % 3) * w, y = (grid_index / 3) * h;
    RectF r = new RectF(x, y, x + w, y + h);
    r.inset(_s.dp(3), _s.dp(3));
    return r;
  }

  int dir_at(float x, float y)
  {
    if (x < 0 || y < 0 || x >= getWidth() || y >= getHeight())
      return -1;
    return GRID[(int)(y * 3 / getHeight()) * 3 + (int)(x * 3 / getWidth())];
  }

  @Override
  protected void onDraw(Canvas c)
  {
    if (_k == null)
      return;
    for (int g = 0; g < 9; g++)
    {
      int i = GRID[g];
      RectF r = cell(g);
      boolean hot = (_dragging && i == _over) || (!_dragging && i == _down);
      _s.fill(c, r, _s.dp(9), i == 0 ? _s.key : _s.key_action);
      if (hot || i == 0)
        _s.outline(c, r, _s.dp(9), hot ? _s.accent : CanvasView.fade(_s.accent, .45f), _s.density * 2);
      if (i != 0)
        _s.string(c, ARROWS[i], r.left + _s.dp(11), r.top + _s.dp(11),
            _s.dp(10), _s.dp(16), CanvasView.fade(_s.sub, .8f));
      if (_k.v[i] == null)
        _s.string(c, "+", r.centerX(), r.centerY(), _s.dp(18), r.width(),
            CanvasView.fade(_s.sub, .6f));
      else if (!(_dragging && i == _down))
        draw_value(c, i, r.centerX(), r.centerY(), r.width());
    }
    if (_dragging)
      draw_value(c, _down, _x, _y - _s.dp(22), getWidth() / 3f);
  }

  private void draw_value(Canvas c, int i, float cx, float cy, float w)
  {
    boolean loc = _k.v[i].startsWith("loc ");
    KeyValue kv = KeyValue.getKeyByName(LayoutModel.strip_loc(_k.v[i]));
    _s.symbol(c, kv, cx, cy, _s.dp(i == 0 ? 24 : 19), w - _s.dp(30),
        loc ? CanvasView.fade(_s.text, .5f) : _s.text);
  }

  @Override
  public boolean onTouchEvent(MotionEvent ev)
  {
    _x = ev.getX();
    _y = ev.getY();
    switch (ev.getActionMasked())
    {
      case MotionEvent.ACTION_DOWN:
        _down_x = _x;
        _down_y = _y;
        _down = dir_at(_x, _y);
        postDelayed(_long_press, 300);
        invalidate();
        return true;
      case MotionEvent.ACTION_MOVE:
        if (_dragging)
          _over = dir_at(_x, _y);
        else if (Math.hypot(_x - _down_x, _y - _down_y)
            > ViewConfiguration.get(getContext()).getScaledTouchSlop())
          cancel();
        invalidate();
        return true;
      case MotionEvent.ACTION_UP:
      {
        int down = _down, over = _over;
        boolean dragging = _dragging;
        cancel();
        if (dragging)
        {
          if (over >= 0 && over != down)
            _l.on_swap(down, over);
        }
        else if (down >= 0)
        {
          performClick();
          _l.on_pick(down);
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
    _down = -1;
    _over = -1;
    _dragging = false;
    invalidate();
  }
}
