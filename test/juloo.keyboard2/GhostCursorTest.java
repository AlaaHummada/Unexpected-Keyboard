package juloo.keyboard2;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class GhostCursorTest
{
  /** An editor that wraps text, with letters of various widths, that applies
      moves only when asked to. */
  static final class Sim implements GhostCursor.Editor
  {
    static final float LINE = 50;
    final String text;
    final int view_lines;
    final GhostCursor g = new GhostCursor(this);
    List<Integer> starts = new ArrayList<Integer>(); // Lines as displayed
    int cur, scroll = 0, moves = 0;
    boolean scheduled = false;

    Sim(String t, float width, int cur_, int view_lines_)
    {
      text = t;
      cur = cur_;
      view_lines = view_lines_;
      starts.add(0);
      float x = 0;
      for (int i = 0; i < t.length(); i++)
      {
        if (t.charAt(i) == '\n') { starts.add(i + 1); x = 0; continue; }
        x += w(i);
        if (x > width) { starts.add(i); x = w(i); }
      }
    }

    float w(int i)
    {
      char c = text.charAt(i);
      return c == 'i' ? 8 : c == 'W' ? 32 : 18;
    }
    int line(int p)
    {
      int l = 0;
      while (l + 1 < starts.size() && starts.get(l + 1) <= p) l++;
      return l;
    }
    int end(int l)
    {
      return l + 1 < starts.size() ? starts.get(l + 1) - 1 : text.length();
    }
    float x(int p)
    {
      float x = 0;
      for (int i = starts.get(line(p)); i < p; i++) x += w(i);
      return x;
    }
    void anchor()
    {
      int l = line(cur);
      scroll = Math.max(Math.min(scroll, l), l - view_lines + 1);
      float y = (l - scroll) * LINE;
      g.on_anchor(x(cur), y, y + 40);
    }
    public int move_in_line(int dx, int n)
    {
      int i = 0;
      for (; i < n; i++)
      {
        int p = dx > 0 ? cur : cur - 1;
        if (p < 0 || p >= text.length() || text.charAt(p) == '\n') break;
        cur += dx;
        moves++;
      }
      if (i > 0) g.on_selection_changed();
      return i;
    }
    public boolean move_lines(int dy, int n)
    {
      for (int i = 0; i < n; i++)
      {
        int l = line(cur) + dy;
        if (l < 0 || l >= starts.size()) return i > 0;
        float x = x(cur);
        int p = starts.get(l);
        while (p < end(l) && x(p) + w(p) / 2 < x) p++;
        cur = p;
        moves++;
        g.on_selection_changed();
      }
      return true;
    }
    public void schedule(int ms) { scheduled = true; }
    public void ghost_changed() {}
    /** Let the editor and the timers run until nothing is happening. */
    void settle()
    {
      int n = 0;
      while (scheduled)
      {
        scheduled = false;
        anchor();
        scheduled = false;
        g.tick();
        assertTrue("never stops", n++ < 300);
      }
    }
    void start() { g.start(1000, 1500, 15); anchor(); }
    void drag(float x, float y, int parts)
    {
      for (int i = 0; i < parts; i++)
      {
        g.drag(x / parts, y / parts);
        if (i % 3 == 0 && scheduled) { scheduled = false; anchor(); scheduled = false; g.tick(); }
      }
      settle();
    }
    /** Offset closest to the ghost on the line where it is. */
    int nearest()
    {
      // Either line is fine when between two lines
      int l = line(cur);
      if (Math.abs(g.gy - ((l - scroll) * LINE + 20)) > LINE * 0.62f)
        l = Math.max(0, Math.min(starts.size() - 1, scroll + Math.round((g.gy - 20) / LINE)));
      int best = starts.get(l);
      for (int p = best; p <= end(l); p++)
        if (Math.abs(x(p) - g.gx) < Math.abs(x(best) - g.gx)) best = p;
      return best;
    }
  }

  static final String TXT =
    "The WWW is wide, iiiiiiiiii is not and it wraps here\nshort\n\nfour WiWiWi words iii";

  @Test public void reaches_the_closest_letter()
  {
    java.util.Random r = new java.util.Random(1);
    int far = 0;
    for (int i = 0; i < 3000; i++)
    {
      Sim s = new Sim(TXT, 420, r.nextInt(TXT.length() + 1), 100);
      s.start();
      s.drag(r.nextInt(900) - 450, r.nextInt(400) - 200, 1 + r.nextInt(30));
      if (r.nextBoolean())
        s.drag(r.nextInt(900) - 450, r.nextInt(400) - 200, 1 + r.nextInt(30));
      int want = s.nearest();
      assertEquals("line", s.line(want), s.line(s.cur), 1);
      if (s.line(want) != s.line(s.cur) || Math.abs(want - s.cur) > 1)
        far++;
    }
    assertTrue("too far: " + far + "/3000", far < 6);
  }

  @Test public void small_drag_is_one_letter()
  {
    Sim s = new Sim("aaaaaaaaaa", 1000, 5, 9);
    s.start();
    s.drag(18, 3, 5);
    assertEquals(6, s.cur);
    s.drag(-36, -3, 5);
    assertEquals(4, s.cur);
  }

  @Test public void stays_at_the_end_of_a_wrapped_line()
  {
    Sim s = new Sim(TXT, 420, 5, 9);
    s.start();
    s.drag(800, 0, 20);
    assertEquals(0, s.line(s.cur));
    assertEquals(s.end(0), s.cur, 1);
    int m = s.moves;
    s.drag(20, 0, 5); // Doesn't try again
    assertTrue(s.moves - m <= 1);
    s.drag(-820, 0, 20);
    assertEquals(5, s.cur, 1);
  }

  @Test public void does_not_run_away_when_scrolling()
  {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < 200; i++) b.append("line\n");
    Sim s = new Sim(b.toString(), 420, 2, 5);
    s.start();
    s.drag(0, 500, 20);
    int l = s.line(s.cur);
    assertTrue("line " + l, l >= 8 && l <= 12);
    s.drag(0, 0, 5);
    assertEquals(l, s.line(s.cur));
  }

  @Test public void finishes_after_lifting()
  {
    Sim s = new Sim("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", 1000, 0, 9);
    s.start();
    s.g.drag(300, 0);
    s.g.end();
    assertFalse(s.g.is_visible());
    s.settle();
    assertEquals(17, s.cur, 1);
    assertFalse(s.g._running);
  }

  @Test public void no_position_from_the_editor()
  {
    Sim s = new Sim("aaa", 1000, 0, 9);
    s.g.start(1000, 1500, 15);
    s.g.drag(100, 0);
    assertFalse(s.g.is_active());
    assertEquals(0, s.moves);
    s.g.end();
    assertFalse(s.g._running);
  }

  @Test public void newline_is_a_limit()
  {
    assertEquals(2, KeyEventHandler.chars_until_newline("ab\ncd", "ef\ngh", true, 9));
    assertEquals(2, KeyEventHandler.chars_until_newline("ab\ncd", "ef\ngh", false, 9));
    assertEquals(0, KeyEventHandler.chars_until_newline("ab\n", "", false, 9));
    assertEquals(1, KeyEventHandler.chars_until_newline("", "\uD83D\uDE00", true, 9));
  }
}
