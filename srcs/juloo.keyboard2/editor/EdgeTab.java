package juloo.keyboard2.editor;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.TextView;
import java.util.Collections;
import juloo.keyboard2.R;
import juloo.keyboard2.designer.Style;

/** Small tab on the edge of the screen while the text editor is hidden. Tap it
    or pull it to bring the editor back, drag it up and down to move it. */
final class EdgeTab extends TextView
{
  final MiniEditor _editor;
  final WindowManager _wm;
  final WindowManager.LayoutParams _lp;
  final int _side;
  final int _slop;
  final Style _s;
  float _x, _y;
  int _start_y;
  boolean _moving;

  EdgeTab(MiniEditor e, int side)
  {
    super(e.getContext());
    _editor = e;
    _side = side;
    _s = e._panel._s;
    _wm = (WindowManager)e._app.getSystemService(Context.WINDOW_SERVICE);
    _slop = ViewConfiguration.get(e._app).getScaledTouchSlop();
    setText("✎\uFE0E");
    setTextSize(17);
    setTextColor(_s.accent);
    setGravity(Gravity.CENTER);
    setIncludeFontPadding(false);
    setContentDescription(e._app.getString(R.string.editor_unhide));
    // Only rounded on the side that isn't on the edge
    GradientDrawable bg = _s.box(_s.panel, 0);
    float r = _s.dp(14), l = side < 0 ? 0 : r, t = side < 0 ? r : 0;
    bg.setCornerRadii(new float[]{ l, l, t, t, t, t, l, l });
    bg.setStroke(Math.max(1, _s.dp(1)), _s.accent);
    setBackground(bg);
    setAlpha(0.9f);
    _lp = new WindowManager.LayoutParams(_s.dp(30), _s.dp(72),
        Build.VERSION.SDK_INT >= 26
          ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
          : WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT);
    _lp.gravity = Gravity.TOP | (side < 0 ? Gravity.LEFT : Gravity.RIGHT);
    setOnClickListener(new OnClickListener() {
      public void onClick(View _v) { _editor.unhide(); }
    });
  }

  /** Returns [false] if the permission was removed. */
  boolean attach(int center_y)
  {
    set_y(center_y - _lp.height / 2);
    try { _wm.addView(this, _lp); return true; }
    catch (RuntimeException _e) { return false; }
  }

  void detach() { _wm.removeView(this); }

  void set_y(int y)
  {
    int h = _editor._app.getResources().getDisplayMetrics().heightPixels;
    _lp.y = MiniEditor.clamp(y, 0, h - _lp.height);
  }

  @Override
  protected void onLayout(boolean c, int l, int t, int r, int b)
  {
    super.onLayout(c, l, t, r, b);
    // Pulling the tab must not be the Back gesture
    if (Build.VERSION.SDK_INT >= 29)
      setSystemGestureExclusionRects(
          Collections.singletonList(new Rect(0, 0, r - l, b - t)));
  }

  @Override
  public boolean onTouchEvent(MotionEvent ev)
  {
    float dx = ev.getRawX() - _x, dy = ev.getRawY() - _y;
    switch (ev.getActionMasked())
    {
      case MotionEvent.ACTION_DOWN:
        _x = ev.getRawX();
        _y = ev.getRawY();
        _start_y = _lp.y;
        _moving = false;
        return true;
      case MotionEvent.ACTION_MOVE:
        if (!_moving && Math.abs(dy) > _slop && Math.abs(dy) > Math.abs(dx))
          _moving = true;
        if (_moving)
        {
          set_y(_start_y + (int)dy);
          _wm.updateViewLayout(this, _lp);
        }
        return true;
      case MotionEvent.ACTION_UP:
        // Tapped or pulled away from the edge
        if (!_moving && (-dx * _side > _slop
              || (Math.abs(dx) <= _slop && Math.abs(dy) <= _slop)))
          performClick();
        return true;
    }
    return true;
  }
}
