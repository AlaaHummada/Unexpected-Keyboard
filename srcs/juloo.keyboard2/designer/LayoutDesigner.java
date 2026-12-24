package juloo.keyboard2.designer;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.XmlResourceParser;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import juloo.keyboard2.CustomLayoutEditDialog;
import juloo.keyboard2.KeyboardData;
import juloo.keyboard2.KeyValue;
import juloo.keyboard2.R;
import org.xmlpull.v1.XmlPullParser;

/** Full screen visual editor for keyboard layouts. */
public final class LayoutDesigner extends Dialog
{
  public interface Callback
  {
    /** [xml] is [null] when the user removes the layout. */
    void on_save(String xml);
  }

  static final int MAX_UNDO = 100;

  final Style _s;
  final Callback _cb;
  final boolean _allow_remove;
  final LayoutModel.Row _standard_row;
  LayoutModel _m;
  /** Description when it was last saved, to know if there are changes. */
  String _saved;
  final Deque<LayoutModel> _undo = new ArrayDeque<LayoutModel>();
  final Deque<LayoutModel> _redo = new ArrayDeque<LayoutModel>();

  CanvasView _canvas;
  PadView _pad;
  TextView _title, _undo_btn, _redo_btn;
  TextView _width_val, _gap_val, _height_val;
  TextView _style_btn, _shift_btn, _fn_btn, _circle_btn;

  /** Read a layout from its description. Throws if it's not valid. */
  public static LayoutModel load(String xml) throws Exception
  {
    KeyboardData.load_string_exn(xml); // Validate
    XmlPullParser p = Xml.newPullParser();
    p.setInput(new StringReader(xml));
    return LayoutModel.parse(p);
  }

  /** Read a layout bundled with the app. */
  public static LayoutModel load(Context ctx, int res_id) throws Exception
  {
    XmlResourceParser p = ctx.getResources().getXml(res_id);
    try { return LayoutModel.parse(p); }
    finally { p.close(); }
  }

  /** [is_new] is whether the layout isn't saved yet. */
  public LayoutDesigner(Context ctx, LayoutModel m, boolean is_new,
      boolean allow_remove, Callback cb)
  {
    super(ctx, R.style.designerTheme);
    _s = new Style(getContext());
    _m = m;
    _cb = cb;
    _allow_remove = allow_remove;
    _saved = is_new ? "" : m.to_xml();
    LayoutModel.Row row;
    try { row = load(ctx, R.xml.bottom_row).rows.get(0); }
    catch (Exception _e)
    {
      row = new LayoutModel.Row();
      row.keys.add(new LayoutModel.Key("space"));
    }
    _standard_row = row;
    setContentView(build());
    getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT);
    getWindow().setSoftInputMode(
        WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
    _canvas.select(0, 0);
    update();
  }

  /** Building the screen */

  private View build()
  {
    Context ctx = getContext();
    final LinearLayout root = new LinearLayout(ctx);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(_s.bg);
    root.setFitsSystemWindows(true);
    root.addView(build_top_bar(), new LinearLayout.LayoutParams(-1, -2));
    _canvas = new CanvasView(ctx, _s, _m, _standard_row, _canvas_listener);
    ScrollView canvas_scroll = new ScrollView(ctx);
    canvas_scroll.setFillViewport(false);
    canvas_scroll.addView(_canvas, new ViewGroup.LayoutParams(-1, -2));
    ScrollView panel_scroll = new ScrollView(ctx);
    panel_scroll.setBackgroundColor(_s.panel);
    panel_scroll.addView(build_panel(), new ViewGroup.LayoutParams(-1, -2));
    root.addView(new SplitLayout(ctx, canvas_scroll, panel_scroll),
        new LinearLayout.LayoutParams(-1, 0, 1f));
    return root;
  }

  /** The keyboard above the panel, or beside it on wide screens. */
  static final class SplitLayout extends ViewGroup
  {
    final View _a, _b;

    SplitLayout(Context ctx, View a, View b)
    {
      super(ctx);
      _a = a;
      _b = b;
      addView(a);
      addView(b);
    }

    @Override
    protected void onMeasure(int ws, int hs)
    {
      int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
      float d = getResources().getDisplayMetrics().density;
      if (w > h * 1.2f && w > 640 * d)
      {
        int bw = (int)Math.min(380 * d, w * 0.42f);
        _a.measure(exactly(w - bw), exactly(h));
        _b.measure(exactly(bw), exactly(h));
      }
      else
      {
        _a.measure(exactly(w),
            MeasureSpec.makeMeasureSpec((int)(h * 0.55f), MeasureSpec.AT_MOST));
        _b.measure(exactly(w), exactly(Math.max(0, h - _a.getMeasuredHeight())));
      }
      setMeasuredDimension(w, h);
    }

    static int exactly(int v)
    {
      return MeasureSpec.makeMeasureSpec(v, MeasureSpec.EXACTLY);
    }

    @Override
    protected void onLayout(boolean _c, int l, int t, int r, int b)
    {
      _a.layout(0, 0, _a.getMeasuredWidth(), _a.getMeasuredHeight());
      if (_b.getMeasuredWidth() < r - l)
        _b.layout(_a.getMeasuredWidth(), 0, r - l, b - t);
      else
        _b.layout(0, _a.getMeasuredHeight(), r - l, b - t);
    }
  }

  private View build_top_bar()
  {
    LinearLayout bar = row();
    bar.setPadding(_s.dp(8), _s.dp(6), _s.dp(8), _s.dp(6));
    TextView close = _s.button("✕", new View.OnClickListener() {
      public void onClick(View _v) { close(); }
    });
    close.setContentDescription(str(R.string.designer_close));
    add(bar, close, 0);
    _title = _s.text("", 17, _s.text);
    _title.setSingleLine(true);
    _title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    _title.setPadding(_s.dp(8), _s.dp(8), _s.dp(4), _s.dp(8));
    _title.setOnClickListener(new View.OnClickListener() {
      public void onClick(View _v) { show_options(); }
    });
    bar.addView(_title, new LinearLayout.LayoutParams(0, -2, 1f));
    _undo_btn = _s.button("↩\uFE0E", new View.OnClickListener() {
      public void onClick(View _v) { undo(_undo, _redo); }
    });
    _undo_btn.setContentDescription(str(R.string.designer_undo));
    add(bar, _undo_btn, 0);
    _redo_btn = _s.button("↪\uFE0E", new View.OnClickListener() {
      public void onClick(View _v) { undo(_redo, _undo); }
    });
    _redo_btn.setContentDescription(str(R.string.designer_redo));
    add(bar, _redo_btn, 0);
    TextView opts = _s.button("⚙", new View.OnClickListener() {
      public void onClick(View _v) { show_options(); }
    });
    opts.setContentDescription(str(R.string.designer_options));
    add(bar, opts, 0);
    TextView save = _s.button(str(R.string.designer_save), new View.OnClickListener() {
      public void onClick(View _v) { save(); }
    });
    save.setTextColor(_s.on_accent);
    save.setBackground(_s.box(_s.accent, 10));
    add(bar, save, 0);
    return bar;
  }

  private View build_panel()
  {
    LinearLayout p = new LinearLayout(getContext());
    p.setOrientation(LinearLayout.VERTICAL);
    p.setPadding(_s.dp(14), _s.dp(10), _s.dp(14), _s.dp(24));
    p.setGravity(Gravity.CENTER_HORIZONTAL);

    p.addView(section(R.string.designer_section_key, R.string.designer_section_key_hint));
    _pad = new PadView(getContext(), _s, _pad_listener);
    LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
    pl.gravity = Gravity.CENTER_HORIZONTAL;
    p.addView(_pad, pl);

    LinearLayout l = row();
    _width_val = stepper(l, R.string.designer_width, new Step() {
      public void step(int d)
      {
        LayoutModel.Key k = key();
        k.width = CanvasView.snap(k.width + d * 0.25f);
      }
    });
    _gap_val = stepper(l, R.string.designer_gap, new Step() {
      public void step(int d)
      {
        LayoutModel.Key k = key();
        k.shift = Math.max(0f, Math.min(5f, k.shift + d * 0.25f));
      }
    });
    p.addView(l);

    l = row();
    weigh(l, R.string.designer_add_left, new Runnable() { public void run() { add_key(0); } });
    weigh(l, R.string.designer_add_right, new Runnable() { public void run() { add_key(1); } });
    p.addView(l);
    l = row();
    weigh(l, R.string.designer_duplicate, new Runnable() { public void run() {
      push_undo();
      _m.add_key(_canvas._row, _canvas._col + 1, key().copy());
      _canvas._col++;
      changed();
    }});
    weigh(l, R.string.designer_delete_key, new Runnable() { public void run() {
      push_undo();
      _m.remove_key(_canvas._row, _canvas._col);
      changed();
    }}).setTextColor(_s.danger);
    p.addView(l);

    p.addView(section(R.string.designer_section_behavior, 0));
    l = row();
    _shift_btn = weigh(l, 0, new Runnable() { public void run() { pick_mapping("shift"); } });
    _fn_btn = weigh(l, 0, new Runnable() { public void run() { pick_mapping("fn"); } });
    p.addView(l);
    l = row();
    _circle_btn = weigh(l, 0, new Runnable() { public void run() { pick_circle(); } });
    _style_btn = weigh(l, 0, new Runnable() { public void run() { pick_style(); } });
    p.addView(l);

    p.addView(section(R.string.designer_section_row, 0));
    l = row();
    _height_val = stepper(l, R.string.designer_height, new Step() {
      public void step(int d)
      {
        LayoutModel.Row r = _m.rows.get(_canvas._row);
        r.height = Math.max(LayoutModel.MIN_HEIGHT,
            Math.min(LayoutModel.MAX_HEIGHT, Math.round((r.height + d * 0.1f) * 100f) / 100f));
      }
    });
    weigh(l, R.string.designer_fill, new Runnable() { public void run() {
      push_undo();
      _m.fill_row(_canvas._row);
      changed();
    }});
    p.addView(l);
    l = row();
    weigh(l, R.string.designer_row_above, new Runnable() { public void run() { add_row(0); } });
    weigh(l, R.string.designer_row_below, new Runnable() { public void run() { add_row(1); } });
    p.addView(l);
    l = row();
    weigh(l, R.string.designer_row_up, new Runnable() { public void run() { move_row(-1); } });
    weigh(l, R.string.designer_row_down, new Runnable() { public void run() { move_row(1); } });
    weigh(l, R.string.designer_row_delete, new Runnable() { public void run() { delete_row(); } })
      .setTextColor(_s.danger);
    p.addView(l);
    return p;
  }

  private LinearLayout row()
  {
    LinearLayout l = new LinearLayout(getContext());
    l.setGravity(Gravity.CENTER_VERTICAL);
    l.setPadding(0, _s.dp(4), 0, _s.dp(4));
    return l;
  }

  private void add(LinearLayout l, View v, float weight)
  {
    LinearLayout.LayoutParams p =
      new LinearLayout.LayoutParams(weight > 0 ? 0 : -2, -2, weight);
    p.setMargins(_s.dp(3), 0, _s.dp(3), 0);
    l.addView(v, p);
  }

  private TextView weigh(LinearLayout l, int label, final Runnable r)
  {
    TextView b = _s.button(label == 0 ? "" : str(label), new View.OnClickListener() {
      public void onClick(View _v) { r.run(); }
    });
    add(l, b, 1f);
    return b;
  }

  private View section(int title, int hint)
  {
    LinearLayout l = new LinearLayout(getContext());
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(_s.dp(4), _s.dp(8), 0, _s.dp(4));
    l.addView(_s.text(str(title), 13, _s.accent));
    if (hint != 0)
      l.addView(_s.text(str(hint), 12, _s.sub));
    l.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
    return l;
  }

  interface Step { void step(int direction); }

  /** "−  Label 1.5  +". Returns the text in the middle. */
  private TextView stepper(LinearLayout parent, int label, final Step s)
  {
    LinearLayout l = new LinearLayout(getContext());
    l.setGravity(Gravity.CENTER_VERTICAL);
    l.setBackground(_s.box(_s.key_action, 10));
    TextView minus = _s.button("−", new View.OnClickListener() {
      public void onClick(View _v) { push_undo(); s.step(-1); changed(); }
    });
    TextView plus = _s.button("+", new View.OnClickListener() {
      public void onClick(View _v) { push_undo(); s.step(1); changed(); }
    });
    minus.setContentDescription(str(label) + " −");
    plus.setContentDescription(str(label) + " +");
    TextView val = _s.text("", 13, _s.text);
    val.setGravity(Gravity.CENTER);
    l.addView(minus);
    l.addView(val, new LinearLayout.LayoutParams(0, -2, 1f));
    l.addView(plus);
    add(parent, l, 1f);
    return val;
  }

  private String str(int id, Object... args)
  {
    return getContext().getString(id, args);
  }

  /** State */

  LayoutModel.Key key()
  {
    return _m.rows.get(_canvas._row).keys.get(_canvas._col);
  }

  /** To be called before modifying [_m]. */
  void push_undo()
  {
    _undo.push(_m.copy());
    if (_undo.size() > MAX_UNDO)
      _undo.removeLast();
    _redo.clear();
  }

  /** To be called after modifying [_m]. */
  void changed()
  {
    _canvas.refresh();
    update();
  }

  void undo(Deque<LayoutModel> from, Deque<LayoutModel> to)
  {
    if (from.isEmpty())
      return;
    to.push(_m);
    _m = from.pop();
    _canvas.set_model(_m);
    update();
  }

  boolean is_modified() { return !_m.to_xml().equals(_saved); }

  /** Refresh everything around the canvas. */
  void update()
  {
    LayoutModel.Key k = key();
    LayoutModel.Row r = _m.rows.get(_canvas._row);
    _title.setText(_m.name == null || _m.name.equals("")
        ? str(R.string.designer_untitled) : _m.name);
    _undo_btn.setAlpha(_undo.isEmpty() ? .35f : 1f);
    _redo_btn.setAlpha(_redo.isEmpty() ? .35f : 1f);
    _pad.set_key(k);
    _width_val.setText(str(R.string.designer_width) + "\n" + LayoutModel.num(k.width));
    _gap_val.setText(str(R.string.designer_gap) + "\n" + LayoutModel.num(k.shift));
    _height_val.setText(str(R.string.designer_height) + "\n" + LayoutModel.num(r.height));
    _shift_btn.setText(str(R.string.designer_with_shift, mapping_label("shift")));
    _fn_btn.setText(str(R.string.designer_with_fn, mapping_label("fn")));
    _circle_btn.setText(str(R.string.designer_circle,
          k.anticircle == null ? str(R.string.designer_none) : describe(k.anticircle)));
    _style_btn.setText(str(R.string.designer_style, str(style_name(k.role))));
  }

  private String mapping_label(String mod)
  {
    String b = _m.get_mapping(mod, key().v[0]);
    return b == null ? str(R.string.designer_auto) : describe(b);
  }

  /** Short readable name of a key. */
  static String describe(String key)
  {
    key = LayoutModel.strip_loc(key);
    String d = KeyCatalog.describe(key);
    if (d != null)
      return d;
    KeyValue kv = KeyValue.getKeyByName(key);
    // Symbols from the icon font can't be shown in a text
    return kv.hasFlagsAny(KeyValue.FLAG_KEY_FONT) ? key : Style.visible(kv.getString());
  }

  /** Listeners */

  final CanvasView.Listener _canvas_listener = new CanvasView.Listener() {
    public void on_select(int _r, int _c) { if (_pad != null) update(); }
    public void on_before_change() { push_undo(); }
    public void on_changed() { update(); }
    public void on_standard_row_tapped()
    {
      new AlertDialog.Builder(getContext())
        .setMessage(R.string.designer_standard_row)
        .setPositiveButton(R.string.designer_make_editable, new DialogInterface.OnClickListener() {
          public void onClick(DialogInterface _d, int _w) { embed_bottom_row(); }
        })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
    }
  };

  final PadView.Listener _pad_listener = new PadView.Listener() {
    public void on_pick(final int dir)
    {
      KeyPicker.show(getContext(), _s, str(DIR_NAMES[dir]), key().v[dir], true,
          new KeyPicker.Callback() {
            public void on_picked(String k)
            {
              push_undo();
              key().v[dir] = k;
              changed();
            }
          });
    }

    public void on_swap(int a, int b)
    {
      push_undo();
      String[] v = key().v;
      String t = v[a];
      v[a] = v[b];
      v[b] = t;
      changed();
    }
  };

  static final int[] DIR_NAMES = new int[]{
    R.string.designer_dir_tap, R.string.designer_dir_nw,
    R.string.designer_dir_ne, R.string.designer_dir_sw,
    R.string.designer_dir_se, R.string.designer_dir_w, R.string.designer_dir_e,
    R.string.designer_dir_n, R.string.designer_dir_s
  };

  /** Actions */

  void add_key(int after)
  {
    push_undo();
    LayoutModel.Key k = new LayoutModel.Key();
    k.width = key().width;
    int c = _canvas._col + after;
    _m.add_key(_canvas._row, c, k);
    _canvas._col = c;
    changed();
  }

  void add_row(int below)
  {
    push_undo();
    LayoutModel.Row r = new LayoutModel.Row();
    // As many blank keys as in the current row
    for (LayoutModel.Key k : _m.rows.get(_canvas._row).keys)
    {
      LayoutModel.Key n = new LayoutModel.Key();
      n.width = k.width;
      n.shift = k.shift;
      r.keys.add(n);
    }
    int i = _canvas._row + below;
    _m.rows.add(i, r);
    _canvas._row = i;
    changed();
  }

  void move_row(int d)
  {
    int from = _canvas._row, to = from + d;
    if (to < 0 || to >= _m.rows.size())
      return;
    push_undo();
    _m.rows.add(to, _m.rows.remove(from));
    _canvas._row = to;
    changed();
  }

  void delete_row()
  {
    if (_m.rows.size() == 1)
    {
      toast(R.string.designer_last_row);
      return;
    }
    push_undo();
    _m.rows.remove(_canvas._row);
    changed();
  }

  void embed_bottom_row()
  {
    push_undo();
    _m.embed_bottom_row(_standard_row);
    _canvas._row = _m.rows.size() - 1;
    _canvas._col = 0;
    changed();
  }

  void pick_mapping(final String mod)
  {
    final String a = key().v[0];
    if (a == null)
    {
      toast(R.string.designer_empty_key);
      return;
    }
    KeyPicker.show(getContext(), _s,
        str(mod.equals("shift") ? R.string.designer_shift_title
          : R.string.designer_fn_title, describe(a)),
        _m.get_mapping(mod, a), true, new KeyPicker.Callback() {
          public void on_picked(String b)
          {
            push_undo();
            _m.set_mapping(mod, a, b);
            changed();
          }
        });
  }

  void pick_circle()
  {
    KeyPicker.show(getContext(), _s, str(R.string.designer_circle_title),
        key().anticircle, true, new KeyPicker.Callback() {
          public void on_picked(String k)
          {
            push_undo();
            key().anticircle = k;
            changed();
          }
        });
  }

  static final String[] ROLES = new String[]{ null, "action", "space_bar" };

  static int style_name(String role)
  {
    if ("action".equals(role)) return R.string.designer_style_action;
    if ("space_bar".equals(role)) return R.string.designer_style_space;
    return R.string.designer_style_normal;
  }

  void pick_style()
  {
    String[] names = new String[ROLES.length];
    for (int i = 0; i < names.length; i++)
      names[i] = str(style_name(ROLES[i]));
    new AlertDialog.Builder(getContext())
      .setTitle(R.string.designer_style_title)
      .setItems(names, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface _d, int i)
        {
          push_undo();
          key().role = ROLES[i];
          changed();
        }
      })
      .show();
  }

  /** Layout-wide options. */
  void show_options()
  {
    Context ctx = getContext();
    LinearLayout l = new LinearLayout(ctx);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(_s.dp(20), _s.dp(8), _s.dp(20), _s.dp(8));
    l.addView(_s.text(str(R.string.designer_name), 13, _s.sub));
    final EditText name = KeyPicker.edit(ctx, R.string.designer_untitled);
    name.setText(_m.name);
    l.addView(name);
    final CheckBox bottom = check(l, R.string.designer_opt_bottom_row, _m.bottom_row);
    final CheckBox number = check(l, R.string.designer_opt_number_row, _m.embedded_number_row);
    final CheckBox locale = check(l, R.string.designer_opt_locale, _m.locale_extra_keys);
    l.addView(_s.text(str(R.string.designer_opt_script), 13, _s.sub));
    final EditText script = KeyPicker.edit(ctx, R.string.designer_opt_script_hint);
    script.setText(_m.script);
    l.addView(script);
    final AlertDialog[] d = new AlertDialog[1];
    TextView xml = _s.button(str(R.string.designer_edit_text), new View.OnClickListener() {
      public void onClick(View _v) { d[0].dismiss(); edit_as_text(); }
    });
    LinearLayout r = row();
    add(r, xml, 1f);
    l.addView(r);
    ScrollView sv = new ScrollView(ctx);
    sv.addView(l);
    AlertDialog.Builder b = new AlertDialog.Builder(ctx)
      .setTitle(R.string.designer_options)
      .setView(sv)
      .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface _d, int _w)
        {
          LayoutModel before = _m.copy();
          String n = name.getText().toString().trim();
          _m.name = n.equals("") ? null : n;
          _m.bottom_row = bottom.isChecked();
          _m.embedded_number_row = number.isChecked();
          _m.locale_extra_keys = locale.isChecked();
          String sc = script.getText().toString().trim();
          String old = _m.script == null ? "" : _m.script;
          if (!sc.equals(old))
          {
            _m.script = sc.equals("") ? null : sc;
            _m.numpad_script = null; // Same as [script]
          }
          if (!before.to_xml().equals(_m.to_xml()))
          {
            _undo.push(before);
            _redo.clear();
          }
          changed();
        }
      })
      .setNegativeButton(android.R.string.cancel, null);
    if (_allow_remove)
      b.setNeutralButton(R.string.pref_layouts_remove_custom, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface _d, int _w) { confirm_remove(); }
      });
    d[0] = b.show();
  }

  private CheckBox check(LinearLayout l, int label, boolean on)
  {
    CheckBox c = new CheckBox(getContext());
    c.setText(label);
    c.setChecked(on);
    c.setMinHeight(_s.dp(48));
    l.addView(c);
    return c;
  }

  void edit_as_text()
  {
    CustomLayoutEditDialog.show(getContext(), _m.to_xml(), false,
        new CustomLayoutEditDialog.Callback() {
          public void select(String text)
          {
            try
            {
              LayoutModel n = load(text);
              push_undo();
              _m = n;
              _canvas.set_model(_m);
              update();
            }
            catch (Exception e)
            {
              new AlertDialog.Builder(getContext())
                .setTitle(R.string.designer_invalid)
                .setMessage(e.getMessage())
                .setPositiveButton(android.R.string.ok, null)
                .show();
            }
          }

          public String validate(String text)
          {
            try { load(text); return null; }
            catch (Exception e) { return String.valueOf(e.getMessage()); }
          }
        });
  }

  void confirm_remove()
  {
    new AlertDialog.Builder(getContext())
      .setMessage(R.string.designer_confirm_remove)
      .setPositiveButton(R.string.pref_layouts_remove_custom, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface _d, int _w)
        {
          dismiss();
          _cb.on_save(null);
        }
      })
      .setNegativeButton(android.R.string.cancel, null)
      .show();
  }

  /** Essential keys that are nowhere on the layout. */
  static List<String> missing_keys(LayoutModel m)
  {
    List<String> res = new ArrayList<String>();
    if (!m.has_key("backspace"))
      res.add(KeyCatalog.describe("backspace"));
    if (!m.bottom_row) // The standard bottom row has these
      for (String k : new String[]{ "space", "enter" })
        if (!m.has_key(k))
          res.add(KeyCatalog.describe(k));
    return res;
  }

  void save()
  {
    List<String> missing = missing_keys(_m);
    if (missing.isEmpty())
    {
      do_save();
      return;
    }
    new AlertDialog.Builder(getContext())
      .setTitle(R.string.designer_missing_title)
      .setMessage(str(R.string.designer_missing,
            android.text.TextUtils.join(", ", missing)))
      .setPositiveButton(R.string.designer_save_anyway, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface _d, int _w) { do_save(); }
      })
      .setNegativeButton(R.string.designer_keep_editing, null)
      .show();
  }

  void do_save()
  {
    String xml = _m.to_xml();
    dismiss();
    _cb.on_save(xml);
    toast(R.string.designer_saved);
  }

  void close()
  {
    if (!is_modified())
    {
      dismiss();
      return;
    }
    new AlertDialog.Builder(getContext())
      .setMessage(R.string.designer_unsaved)
      .setPositiveButton(R.string.designer_save, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface _d, int _w) { save(); }
      })
      .setNegativeButton(R.string.designer_discard, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface _d, int _w) { dismiss(); }
      })
      .setNeutralButton(R.string.designer_keep_editing, null)
      .show();
  }

  @Override
  public void onBackPressed() { close(); }

  private void toast(int msg)
  {
    Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
  }
}
