package juloo.keyboard2;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Build.VERSION;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Panel above the keyboard to insert signs that are on no layout: cuneiform,
    hieroglyphs, kanji, symbols... While it's open, typing searches the signs
    instead of writing in the app. */
public final class SignPickerView extends LinearLayout
{
  public interface Callback
  {
    void insert_sign(String sign);
  }

  static final String PREFS = "signs";
  static final int MAX_RECENT = 80, MAX_RESULTS = 300;

  /** Loaded the first time the panel is opened. */
  static List<SignIndex> _indexes = null;
  static final ExecutorService _worker = Executors.newSingleThreadExecutor();
  final Handler _main = new Handler(Looper.getMainLooper());

  Callback _callback = null;
  final int _text, _sub, _key;
  final float _density;
  final TextView _status;
  final LinearLayout _tabs;
  final GridView _grid;
  final Adapter _adapter = new Adapter();
  final StringBuilder _query = new StringBuilder();
  List<String> _shown = new ArrayList<String>();
  /** Title of the section shown when not searching, "" for the recent ones. */
  String _section = "";
  /** Incremented for each request, to ignore outdated answers. */
  int _request = 0;

  public SignPickerView(Context ctx, AttributeSet attrs)
  {
    super(ctx, attrs);
    TypedArray a = ctx.obtainStyledAttributes(new int[]{ R.attr.colorLabel });
    _text = a.getColor(0, 0xFFFFFFFF);
    a.recycle();
    a = ctx.obtainStyledAttributes(new int[]{ R.attr.colorSubLabel });
    _sub = a.getColor(0, 0xFFCCCCCC);
    a.recycle();
    a = ctx.obtainStyledAttributes(new int[]{ R.attr.colorKeyAction });
    _key = a.getColor(0, 0xFF444444);
    a.recycle();
    _density = getResources().getDisplayMetrics().density;
    setOrientation(VERTICAL);

    LinearLayout top = new LinearLayout(ctx);
    top.setGravity(Gravity.CENTER_VERTICAL);
    _status = text(16, _text);
    _status.setSingleLine(true);
    _status.setEllipsize(TextUtils.TruncateAt.END);
    _status.setPadding(dp(12), 0, dp(4), 0);
    top.addView(_status, new LayoutParams(0, dp(40), 1f));
    TextView close = text(18, _text);
    close.setText("✕");
    close.setGravity(Gravity.CENTER);
    close.setContentDescription(ctx.getString(R.string.signs_close));
    close.setOnClickListener(new OnClickListener() {
      public void onClick(View _v) { close(); }
    });
    top.addView(close, new LayoutParams(dp(48), dp(40)));
    addView(top);

    HorizontalScrollView scroll = new HorizontalScrollView(ctx);
    scroll.setHorizontalScrollBarEnabled(false);
    _tabs = new LinearLayout(ctx);
    _tabs.setPadding(dp(6), 0, dp(6), dp(4));
    scroll.addView(_tabs);
    addView(scroll);

    _grid = new GridView(ctx);
    _grid.setNumColumns(GridView.AUTO_FIT);
    _grid.setColumnWidth(dp(44));
    _grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    _grid.setAdapter(_adapter);
    _grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
      public void onItemClick(AdapterView<?> _p, View _v, int pos, long _id)
      { insert(pos); }
    });
    _grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
      public boolean onItemLongClick(AdapterView<?> _p, View _v, int pos, long _id)
      { describe(_shown.get(pos)); return true; }
    });
    addView(_grid, new LayoutParams(-1, dp(138)));
  }

  int dp(float v) { return Math.round(v * _density); }

  TextView text(int size, int color)
  {
    TextView t = new TextView(getContext());
    t.setTextColor(color);
    t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
    t.setGravity(Gravity.CENTER_VERTICAL);
    return t;
  }

  /** Opening and closing */

  public boolean is_open() { return getVisibility() == VISIBLE; }

  public void open(Callback cb)
  {
    _callback = cb;
    _query.setLength(0);
    // Leave some room for the app in landscape
    boolean small = getResources().getConfiguration().screenHeightDp < 480;
    _grid.getLayoutParams().height = dp(small ? 46 : 138);
    setVisibility(VISIBLE);
    SharedPreferences p = prefs();
    _section = (p == null) ? "" : p.getString("section", "");
    if (_section.equals("") && recent().isEmpty())
      _section = "Cuneiform";
    refresh();
  }

  public void close()
  {
    _request++;
    _query.setLength(0);
    set_shown(new ArrayList<String>());
    setVisibility(GONE);
  }

  /** Storage isn't available while the phone is locked. */
  SharedPreferences prefs()
  {
    try { return getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    catch (Exception _e) { return null; }
  }

  List<String> recent()
  {
    SharedPreferences p = prefs();
    String s = (p == null) ? "" : p.getString("recent", "");
    return s.equals("") ? new ArrayList<String>()
      : new ArrayList<String>(Arrays.asList(s.split(" ")));
  }

  void insert(int pos)
  {
    if (pos >= _shown.size() || _callback == null)
      return;
    String s = _shown.get(pos);
    _callback.insert_sign(s);
    List<String> r = recent();
    r.remove(s);
    r.add(0, s);
    while (r.size() > MAX_RECENT)
      r.remove(r.size() - 1);
    SharedPreferences p = prefs();
    if (p != null)
      p.edit().putString("recent", TextUtils.join(" ", r)).apply();
    if (_query.length() == 0)
      describe(s);
  }

  /** Typing */

  /** Returns [false] if the key must do what it usually does. */
  public boolean handle_key(KeyValue k)
  {
    if (!is_open())
      return false;
    switch (k.getKind())
    {
      case Char: return type(String.valueOf(k.getChar()));
      case String: return type(k.getString());
      case Editing:
        switch (k.getEditing())
        {
          case SPACE_BAR: return _query.length() > 0 && type(" ");
          case BACKSPACE:
            if (_query.length() == 0)
              return false; // Delete the signs that were inserted
            _query.setLength(_query.offsetByCodePoints(_query.length(), -1));
            refresh();
            return true;
          case FIND: close(); return false;
          default: return false;
        }
      case Keyevent:
        if (k.getKeyevent() == android.view.KeyEvent.KEYCODE_ESCAPE)
        {
          close();
          return true;
        }
        return k.getKeyevent() == android.view.KeyEvent.KEYCODE_ENTER && enter();
      case Event:
        return k.getEvent() == KeyValue.Event.ACTION && enter();
      default: return false;
    }
  }

  boolean type(String s)
  {
    _query.append(s);
    refresh();
    return true;
  }

  /** Insert the first result. */
  boolean enter()
  {
    if (_query.length() == 0)
      return false;
    insert(0);
    return true;
  }

  /** Content */

  void refresh()
  {
    final int req = ++_request;
    final String query = _query.toString();
    final String section = _section;
    final Context ctx = getContext();
    final List<String> recent = recent();
    if (query.length() > 0)
      _status.setText("🔍  " + query);
    else
      _status.setText(R.string.signs_hint);
    _status.setTextColor(query.length() > 0 ? _text : _sub);
    _worker.execute(new Runnable() { public void run() {
      final List<SignIndex> x = load(ctx);
      final List<String> l = visible_only(signs(x, query, section, recent));
      _main.post(new Runnable() { public void run() {
        if (req != _request)
          return;
        update_tabs(x);
        set_shown(l);
        _grid.setSelection(0);
        if (query.length() > 0)
          _status.setText(l.isEmpty()
              ? "🔍  " + query + "   " + getContext().getString(R.string.find_no_match)
              : "🔍  " + query + "    " + l.get(0) + "  " + describe_text(x, l.get(0)));
      }});
    }});
  }

  static List<SignIndex> load(Context ctx)
  {
    if (_indexes == null)
    {
      List<SignIndex> l = new ArrayList<SignIndex>();
      for (String f : new String[]{ "signs.txt", "kanji.txt" })
      {
        try { l.add(new SignIndex(Utils.read_all_utf8(ctx.getAssets().open(f)))); }
        catch (Exception e) { Logs.exn("Failed to load " + f, e); }
      }
      _indexes = l;
    }
    return _indexes;
  }

  static List<String> signs(List<SignIndex> x, String query, String section, List<String> recent)
  {
    List<String> r = new ArrayList<String>();
    if (query.length() > 0)
    {
      // Some signs are in several sections
      java.util.Set<String> seen = new java.util.LinkedHashSet<String>();
      for (SignIndex.Match m : SignIndex.search(x, query, MAX_RESULTS))
        seen.add(m.index.sign(m.line));
      r.addAll(seen);
      return r;
    }
    if (section.equals(""))
      return recent;
    for (SignIndex i : x)
      for (SignIndex.Section s : i.sections())
        if (s.title.equals(section))
          for (int l = s.first; l < s.last; l++)
            r.add(i.sign(l));
    return r;
  }

  /** Remove signs that the phone has no font for. */
  static List<String> visible_only(List<String> l)
  {
    if (VERSION.SDK_INT < 23)
      return l;
    Paint p = new Paint();
    List<String> r = new ArrayList<String>(l.size());
    for (String s : l)
      if (p.hasGlyph(s))
        r.add(s);
    return r;
  }

  static String describe_text(List<SignIndex> x, String sign)
  {
    if (x != null)
      for (SignIndex i : x)
      {
        int l = i.find(sign);
        if (l >= 0)
          return i.describe(l);
      }
    return "";
  }

  void describe(String sign)
  {
    _status.setTextColor(_text);
    _status.setText(sign + "  " + describe_text(_indexes, sign));
  }

  void set_shown(List<String> l)
  {
    _shown = l;
    _adapter.notifyDataSetChanged();
  }

  void update_tabs(List<SignIndex> x)
  {
    if (_tabs.getChildCount() == 0)
    {
      add_tab("", getContext().getString(R.string.signs_recent));
      for (SignIndex i : x)
        for (SignIndex.Section s : i.sections())
          // The kanji are next to the other big ones
          add_tab(s.title, s.title);
    }
    for (int i = 0; i < _tabs.getChildCount(); i++)
    {
      TextView t = (TextView)_tabs.getChildAt(i);
      boolean on = _query.length() == 0 && t.getTag().equals(_section);
      GradientDrawable d = new GradientDrawable();
      d.setCornerRadius(dp(14));
      d.setColor(on ? _text : _key);
      t.setBackground(d);
      // The label's color is the opposite of the keyboard's
      t.setTextColor(on ? _key | 0xFF000000 : _text);
    }
  }

  void add_tab(final String section, String label)
  {
    TextView t = text(13, _text);
    t.setText(label);
    t.setTag(section);
    t.setPadding(dp(12), 0, dp(12), 0);
    t.setOnClickListener(new OnClickListener() {
      public void onClick(View _v)
      {
        _section = section;
        _query.setLength(0);
        SharedPreferences p = prefs();
        if (p != null)
          p.edit().putString("section", section).apply();
        refresh();
      }
    });
    LayoutParams p = new LayoutParams(-2, dp(30));
    p.setMargins(dp(3), 0, dp(3), 0);
    int at = section.equals("Kanji") ? 3 : _tabs.getChildCount();
    _tabs.addView(t, at, p);
  }

  final class Adapter extends BaseAdapter
  {
    public int getCount() { return _shown.size(); }
    public Object getItem(int i) { return _shown.get(i); }
    public long getItemId(int i) { return i; }

    public View getView(int i, View v, ViewGroup _p)
    {
      TextView t = (TextView)v;
      if (t == null)
      {
        t = text(23, _text);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        t.setLayoutParams(new GridView.LayoutParams(-1, dp(46)));
      }
      String s = _shown.get(i);
      t.setText(s);
      // Some cuneiform signs are very wide
      t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 23);
      float w = t.getPaint().measureText(s);
      if (w > dp(42))
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(9, 23 * dp(42) / w));
      return t;
    }
  }
}
