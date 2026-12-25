package juloo.keyboard2;

/** Trackpad with a floating cursor: a "ghost" follows the finger freely while
    the real cursor is walked to the closest place in the text with arrow
    keys. The editor reports where the real cursor is after each move, see
    [CursorAnchorInfo]. This class only contains the logic, positions are in
    pixels on the screen. */
public final class GhostCursor
{
  public interface Editor
  {
    /** Move up to [n] characters sideways without leaving the paragraph.
        Returns the number of steps made, 0 if there's nothing further. */
    int move_in_line(int dx, int n);
    /** Move one or several lines. Returns [false] when it's not possible. */
    boolean move_lines(int dy, int n);
    /** Call [tick] after a delay, replacing the previous call. */
    void schedule(int ms);
    /** The ghost has moved, appeared or disappeared. */
    void ghost_changed();
  }

  /** Time for the editor to settle after it reported a position. */
  static final int SETTLE_MS = 12;
  /** Give up waiting for the editor. */
  static final int TIMEOUT_MS = 140;
  static final int MAX_CHARS = 4, MAX_LINES = 5;
  /** Moves allowed after the finger is lifted. */
  static final int MAX_FINISH = 25;

  final Editor _ed;
  /** Finger down. */
  boolean _held = false;
  /** Still walking to the ghost. */
  boolean _running = false;
  boolean _has_anchor = false;
  float _screen_w, _screen_h;
  float gx, gy; // Ghost, vertically centered
  float cx, ctop, cbottom; // Real cursor
  float _char_w, _line_h;
  /** Last move, waiting for the editor if [_waiting]. */
  boolean _waiting = false;
  int _last_dx, _last_dy, _last_n;
  float _from_x, _from_y;
  boolean _selection_moved;
  /** Directions that lead nowhere from the current line. */
  int _block_x, _block_y;
  /** The cursor went past the end of a wrapped line and is coming back. */
  int _returning = 0;
  int _finish;
  /** Went past the ghost sideways: from now on, move by single characters
      and stop at the closest one. Letters have different widths, without this
      the cursor could go back and forth forever. */
  boolean _fine, _arrived;

  public GhostCursor(Editor ed) { _ed = ed; }

  public void start(float screen_w, float screen_h, float char_w)
  {
    _held = true;
    _running = true;
    _has_anchor = false;
    _waiting = false;
    _screen_w = screen_w;
    _screen_h = screen_h;
    _char_w = char_w;
    _line_h = 0;
    _block_x = _block_y = _returning = 0;
    _finish = MAX_FINISH;
    _fine = _arrived = false;
  }

  /** The finger is lifted: the ghost disappears and the real cursor finishes
      its way. */
  public void end()
  {
    _held = false;
    if (!_has_anchor)
      _running = false;
    else if (!_waiting)
      pursue();
    _ed.ghost_changed();
  }

  /** Stop immediately, for example when typing. */
  public void cancel()
  {
    _held = false;
    _running = false;
    _has_anchor = false;
    _ed.ghost_changed();
  }

  /** Whether the editor tells where its cursor is. */
  public boolean is_active() { return _running && _has_anchor; }
  public boolean is_visible() { return _held && _has_anchor; }

  float cy() { return (ctop + cbottom) / 2; }

  public void drag(float dx, float dy)
  {
    if (!is_active())
      return;
    _fine = _arrived = false;
    gx = clamp(gx + dx, -2 * _char_w, _screen_w + 2 * _char_w);
    float y = clamp(gy + dy, -2 * _line_h, _screen_h + 2 * _line_h);
    if (_block_x != 0 && line_of(y) != line_of(gy))
      _block_x = 0;
    gy = y;
    // Past the first or last line: don't go too far
    if (_block_y > 0) gy = Math.min(gy, cy() + 1.5f * _line_h);
    if (_block_y < 0) gy = Math.max(gy, cy() - 1.5f * _line_h);
    if ((gy - cy()) * _block_y < 0)
      _block_y = 0;
    if ((gx - cx) * _block_x < 0)
      _block_x = 0;
    _ed.ghost_changed();
    if (!_waiting)
      pursue();
  }

  /** Position of the real cursor. */
  public void on_anchor(float x, float top, float bottom)
  {
    if (!_running)
      return;
    cx = x;
    ctop = top;
    cbottom = bottom;
    _line_h = Math.max(_line_h, bottom - top);
    if (!_has_anchor)
    {
      _has_anchor = true;
      gx = x;
      gy = cy();
      _ed.ghost_changed();
      return;
    }
    if (_waiting)
      _ed.schedule(SETTLE_MS);
  }

  public void on_selection_changed() { _selection_moved = true; }

  /** The editor had time to apply the last move. */
  public void tick()
  {
    if (!is_active() || !_waiting)
      return;
    _waiting = false;
    float mx = cx - _from_x, my = cy() - _from_y;
    boolean new_line = Math.abs(my) > 0.5f * _line_h;
    if (_last_dx != 0)
    {
      if (!new_line && _returning == 0
          && Math.signum(gx - cx) == -_last_dx)
      {
        // If the previous position was closer, one last step back
        _arrived = _last_n == 1
          && (_fine || Math.abs(gx - cx) <= Math.abs(gx - _from_x));
        _fine = true;
      }
      if (new_line)
      {
        _block_y = 0;
        // Went to the next line where the text wraps, although the ghost is
        // still at the end of this one: go back and stay there.
        if (_returning == 0 && line_of(gy) != 0
            && Math.signum(gy - cy()) == -Math.signum(my))
        {
          _block_x = _last_dx;
          _returning = MAX_CHARS + 1;
        }
        else
          _returning = 0;
      }
      else if (Math.abs(mx) > 0.5f)
      {
        _char_w = Math.abs(mx) / _last_n;
      }
      else if (_selection_moved) // The text scrolled instead
        gx -= _last_dx * _last_n * _char_w;
      else
        _block_x = _last_dx;
    }
    else
    {
      if (new_line)
      {
        if (_last_n == 1)
          _line_h = Math.abs(my);
        _block_x = 0;
        _fine = _arrived = false;
      }
      else if (_selection_moved)
        gy -= _last_dy * _last_n * _line_h;
      else
        _block_y = _last_dy;
    }
    _ed.ghost_changed();
    pursue();
  }

  /** Number of lines between the real cursor and [y]. */
  int line_of(float y)
  {
    if (_line_h <= 0)
      return 0;
    float d = (y - cy()) / _line_h;
    return Math.abs(d) <= 0.6f ? 0 : (int)Math.signum(d) * Math.max(1, Math.round(Math.abs(d)));
  }

  void pursue()
  {
    if (!_held && --_finish < 0)
    {
      _running = false;
      return;
    }
    if (_returning > 0)
    {
      _returning--;
      if (line_of(gy) != 0 && move(-_block_x, 0, 1))
        return;
      _returning = 0;
    }
    int l = line_of(gy);
    if (l != 0 && Integer.signum(l) != _block_y)
    {
      if (move(0, Integer.signum(l), Math.min(MAX_LINES, Math.abs(l))))
        return;
      _block_y = Integer.signum(l);
    }
    float e = gx - cx;
    int dx = (int)Math.signum(e);
    if (!_arrived && dx != _block_x
        && Math.abs(e) > (_fine ? 0.1f : 0.6f) * _char_w)
    {
      int n = _fine ? 1 : (int)(Math.abs(e) / _char_w * 0.7f);
      if (move(dx, 0, Math.max(1, Math.min(MAX_CHARS, n))))
        return;
      _block_x = dx;
    }
    if (!_held) // Arrived
      _running = false;
  }

  boolean move(int dx, int dy, int n)
  {
    _from_x = cx;
    _from_y = cy();
    _last_dx = dx;
    _last_dy = dy;
    _last_n = n;
    _selection_moved = false;
    if (dx != 0)
      _last_n = _ed.move_in_line(dx, n);
    else if (!_ed.move_lines(dy, n))
      _last_n = 0;
    if (_last_n == 0)
      return false;
    _waiting = true;
    _ed.schedule(TIMEOUT_MS);
    return true;
  }

  static float clamp(float v, float a, float b)
  {
    return Math.max(a, Math.min(b, v));
  }
}
