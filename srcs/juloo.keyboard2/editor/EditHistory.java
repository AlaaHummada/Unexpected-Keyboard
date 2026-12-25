package juloo.keyboard2.editor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Undo and redo for the text editor. */
public final class EditHistory
{
  /** Font of a part of the removed text. */
  public static final class Font
  {
    public final int start, end;
    public final String id;
    Font(int s, int e, String i) { start = s; end = e; id = i; }
  }

  /** [removed] was replaced by [inserted] at [start]. */
  public static final class Edit
  {
    public int start;
    public String removed, inserted;
    /** Undone together with the previous edit. */
    public boolean joined;
    /** Fonts of [removed], [null] if there's none. */
    public List<Font> fonts = null;
    Edit(int s, String r, String i, boolean j) { start = s; removed = r; inserted = i; joined = j; }
    int size() { return removed.length() + inserted.length(); }
  }

  static final int MAX_EDITS = 1000;
  static final int MAX_CHARS = 4000000;

  final Deque<Edit> _undo = new ArrayDeque<Edit>();
  final Deque<Edit> _redo = new ArrayDeque<Edit>();
  int _chars = 0;
  /** Whether the next edit can be merged into the last one. */
  boolean _mergeable = false;

  public void clear()
  {
    _undo.clear();
    _redo.clear();
    _chars = 0;
    _mergeable = false;
  }

  public void record(int start, String removed, String inserted, boolean joined,
      List<Font> fonts)
  {
    if (removed.equals(inserted))
      return;
    for (Edit e : _redo)
      _chars -= e.size();
    _redo.clear();
    if (!joined && _mergeable && merge(_undo.peek(), start, removed, inserted, fonts))
    {
      _chars += removed.length() + inserted.length();
      return;
    }
    Edit e = new Edit(start, removed, inserted, joined);
    e.fonts = fonts;
    _undo.push(e);
    _chars += e.size();
    _mergeable = !joined && removed.length() + inserted.length() == 1;
    while (_undo.size() > 1 && (_undo.size() > MAX_EDITS || _chars > MAX_CHARS))
      _chars -= _undo.removeLast().size();
  }

  /** Typing or deleting letters one by one is undone word by word. */
  static boolean merge(Edit last, int start, String removed, String inserted,
      List<Font> fonts)
  {
    if (last == null)
      return false;
    if (removed.length() == 0 && inserted.length() == 1
        && last.removed.length() == 0
        && start == last.start + last.inserted.length())
    {
      char prev = last.inserted.charAt(last.inserted.length() - 1);
      char c = inserted.charAt(0);
      if (c == '\n' || prev == '\n'
          || (Character.isWhitespace(prev) && !Character.isWhitespace(c)))
        return false;
      last.inserted += inserted;
      return true;
    }
    if (inserted.length() == 0 && removed.length() == 1
        && last.inserted.length() == 0
        && start + 1 == last.start)
    {
      char next = last.removed.charAt(0);
      char c = removed.charAt(0);
      if (c == '\n' || next == '\n'
          || (Character.isWhitespace(c) && !Character.isWhitespace(next)))
        return false;
      last.removed = removed + last.removed;
      if (fonts != null || last.fonts != null)
      {
        List<Font> l = new ArrayList<Font>();
        if (fonts != null)
          l.addAll(fonts);
        if (last.fonts != null)
          for (Font f : last.fonts)
            l.add(new Font(f.start + 1, f.end + 1, f.id));
        last.fonts = l;
      }
      last.start = start;
      return true;
    }
    return false;
  }

  public boolean can_undo() { return !_undo.isEmpty(); }
  public boolean can_redo() { return !_redo.isEmpty(); }

  /** Next edit to revert or [null]. To be called again while the returned
      edit is [joined]. */
  public Edit undo()
  {
    _mergeable = false;
    if (_undo.isEmpty())
      return null;
    Edit e = _undo.pop();
    _redo.push(e);
    return e;
  }

  /** Next edit to apply again or [null]. To be called again while
      [redo_joined]. */
  public Edit redo()
  {
    _mergeable = false;
    if (_redo.isEmpty())
      return null;
    Edit e = _redo.pop();
    _undo.push(e);
    return e;
  }

  public boolean redo_joined() { return !_redo.isEmpty() && _redo.peek().joined; }
}
