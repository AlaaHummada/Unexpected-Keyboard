package juloo.keyboard2;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.CursorAnchorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;

/** Draws the cursor of [GhostCursor] above the app being typed in, and
    connects it to the editor. The keyboard's window covers the whole screen
    and lets touches through, so no additional window is needed. */
final class GhostCursorView extends View implements GhostCursor.Editor
{
  final InputMethodService _ime;
  final KeyEventHandler _keys;
  final GhostCursor _ghost = new GhostCursor(this);
  final Handler _handler = new Handler(Looper.getMainLooper());
  final Paint _paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Runnable _tick = new Runnable() { public void run() { _ghost.tick(); } };
  final float _density;
  float _shown_h = 0;

  GhostCursorView(InputMethodService ime, KeyEventHandler keys)
  {
    super(ime);
    _ime = ime;
    _keys = keys;
    _density = ime.getResources().getDisplayMetrics().density;
    setVisibility(GONE);
  }

  void start()
  {
    _handler.removeCallbacks(_tick);
    InputConnection conn = _ime.getCurrentInputConnection();
    if (conn == null)
      return;
    View decor = _ime.getWindow().getWindow().getDecorView();
    if (getParent() != decor)
    {
      if (getParent() != null)
        ((ViewGroup)getParent()).removeView(this);
      ((ViewGroup)decor).addView(this, new FrameLayout.LayoutParams(1, 1));
    }
    _ghost.start(decor.getWidth(), decor.getHeight(), 8 * _density);
    conn.requestCursorUpdates(InputConnection.CURSOR_UPDATE_IMMEDIATE
        | InputConnection.CURSOR_UPDATE_MONITOR);
  }

  /** Returns [false] if the editor doesn't tell where its cursor is. */
  boolean drag(float dx, float dy)
  {
    if (!_ghost.is_active())
      return false;
    _ghost.drag(dx, dy);
    return true;
  }

  void end()
  {
    _ghost.end();
    stop_updates_if_done();
  }

  void cancel()
  {
    if (!_ghost._running)
      return;
    _ghost.cancel();
    stop_updates_if_done();
  }

  void stop_updates_if_done()
  {
    if (_ghost._running)
      return;
    _handler.removeCallbacks(_tick);
    InputConnection conn = _ime.getCurrentInputConnection();
    if (conn != null)
      conn.requestCursorUpdates(0);
  }

  void on_anchor_info(CursorAnchorInfo info)
  {
    float x = info.getInsertionMarkerHorizontal();
    float top = info.getInsertionMarkerTop();
    float bottom = info.getInsertionMarkerBottom();
    if (Float.isNaN(x) || Float.isNaN(top) || Float.isNaN(bottom)
        || bottom <= top)
      return;
    float[] p = new float[]{ x, top, x, bottom };
    info.getMatrix().mapPoints(p);
    _ghost.on_anchor(p[0], p[1], p[3]);
  }

  // Implementation of [GhostCursor.Editor]

  public int move_in_line(int dx, int n) { return _keys.trackpad_move_in_line(dx, n); }
  public boolean move_lines(int dy, int n) { return _keys.trackpad_move_lines(dy, n); }

  public void schedule(int ms)
  {
    _handler.removeCallbacks(_tick);
    _handler.postDelayed(_tick, ms);
  }

  public void ghost_changed()
  {
    if (!_ghost.is_visible())
    {
      setVisibility(GONE);
      return;
    }
    float h = (_ghost.cbottom - _ghost.ctop) * 1.15f + 8 * _density;
    int w = (int)(20 * _density);
    if (Math.abs(h - _shown_h) > 1)
    {
      _shown_h = h;
      ViewGroup.LayoutParams p = getLayoutParams();
      p.width = w;
      p.height = (int)h;
      setLayoutParams(p);
    }
    int[] loc = new int[2];
    ((View)getParent()).getLocationOnScreen(loc);
    setTranslationX(_ghost.gx - loc[0] - w / 2f);
    setTranslationY(_ghost.gy - loc[1] - h / 2);
    setVisibility(VISIBLE);
  }

  @Override
  protected void onDraw(Canvas canvas)
  {
    float w = getWidth(), h = getHeight(), d = _density;
    // Soft shadow, then the cursor
    _paint.setColor(0xFF000000);
    for (int i = 3; i >= 1; i--)
    {
      _paint.setAlpha(26);
      float r = (1.5f + i * 1.2f) * d;
      canvas.drawRoundRect(new RectF(w / 2 - r, 4 * d - i * d, w / 2 + r,
            h - 4 * d + i * d), r, r, _paint);
    }
    _paint.setColor(0xD04C9BFF);
    canvas.drawRoundRect(new RectF(w / 2 - 1.75f * d, 4 * d, w / 2 + 1.75f * d,
          h - 4 * d), 1.75f * d, 1.75f * d, _paint);
  }
}
