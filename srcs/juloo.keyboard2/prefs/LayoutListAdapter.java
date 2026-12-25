package juloo.keyboard2.prefs;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import juloo.keyboard2.designer.Style;

/** List of layouts divided into sections that can be opened and closed. While
    searching, every matching layout is shown. */
final class LayoutListAdapter extends BaseAdapter
{
  /** A line: the title of a section or a layout. */
  static final class Line
  {
    /** Index of the layout or -1 for a title. */
    final int layout;
    final String group;
    final int count;
    Line(int l, String g, int c) { layout = l; group = g; count = c; }
  }

  final Context _ctx;
  final Style _s;
  final List<String> _ids;
  final String[] _names;
  /** Section of each layout, empty for layouts that are not in a section. */
  final String[] _groups;
  final boolean _special;
  final String _current;
  final Set<String> _open = new HashSet<String>();
  final List<Line> _lines = new ArrayList<Line>();
  String[] _words = new String[0];

  LayoutListAdapter(Context ctx, List<String> ids, String[] names,
      String[] groups, boolean special, String current)
  {
    _ctx = ctx;
    _s = new Style(ctx);
    _ids = ids;
    _names = names;
    _groups = groups;
    _special = special;
    _current = current;
    // Open the first section and the one of the current layout
    for (String g : groups)
      if (!g.equals("")) { _open.add(g); break; }
    int i = (current == null) ? -1 : ids.indexOf(current);
    if (i >= 0)
      _open.add(groups[i]);
    refresh();
  }

  void search(String query)
  {
    query = query.toLowerCase().trim();
    _words = query.equals("") ? new String[0] : query.split("\\s+");
    refresh();
  }

  /** Match every word of the query against the name, the id and the
      section. */
  boolean matches(int i)
  {
    if (!_special && _groups[i].equals(""))
      return false;
    String hay = (_names[i] + " " + _ids.get(i) + " " + _groups[i]).toLowerCase();
    for (String w : _words)
      if (!hay.contains(w))
        return false;
    return true;
  }

  void refresh()
  {
    _lines.clear();
    int n = _names.length;
    for (int i = 0; i < n;)
    {
      String g = _groups[i];
      List<Integer> found = new ArrayList<Integer>();
      for (; i < n && _groups[i].equals(g); i++)
        if (matches(i))
          found.add(i);
      if (found.isEmpty())
        continue;
      if (!g.equals(""))
        _lines.add(new Line(-1, g, found.size()));
      if (g.equals("") || is_open(g))
        for (int l : found)
          _lines.add(new Line(l, g, 0));
    }
    notifyDataSetChanged();
  }

  boolean is_open(String group) { return _words.length > 0 || _open.contains(group); }

  /** Returns the id of the layout or [null] if it's the title of a section,
      which is then opened or closed. */
  String click(int pos)
  {
    Line l = _lines.get(pos);
    if (l.layout >= 0)
      return _ids.get(l.layout);
    if (_words.length == 0)
    {
      if (!_open.remove(l.group))
        _open.add(l.group);
      refresh();
    }
    return null;
  }

  @Override public int getCount() { return _lines.size(); }
  @Override public Object getItem(int i) { return _lines.get(i); }
  @Override public long getItemId(int i) { return i; }

  @Override
  public View getView(int i, View v, ViewGroup _parent)
  {
    Line l = _lines.get(i);
    TextView t = (v != null) ? (TextView)v : _s.text("", 16, _s.text);
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setMinHeight(_s.dp(46));
    if (l.layout < 0)
    {
      t.setText((is_open(l.group) ? "▾  " : "▸  ") + l.group + "  (" + l.count + ")");
      t.setTextColor(_s.accent);
      t.setTypeface(Typeface.DEFAULT_BOLD);
      t.setPadding(_s.dp(20), _s.dp(6), _s.dp(16), _s.dp(6));
    }
    else
    {
      boolean cur = _ids.get(l.layout).equals(_current);
      t.setText(cur ? "✓ " + _names[l.layout] : _names[l.layout]);
      t.setTextColor(_s.text);
      t.setTypeface(cur ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
      t.setPadding(_s.dp(l.group.equals("") ? 20 : 40), _s.dp(6), _s.dp(16), _s.dp(6));
    }
    return t;
  }
}
