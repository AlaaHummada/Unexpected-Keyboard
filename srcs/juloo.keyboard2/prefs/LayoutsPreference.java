package juloo.keyboard2.prefs;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ArrayAdapter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import juloo.keyboard2.*;
import juloo.keyboard2.designer.LayoutDesigner;
import juloo.keyboard2.designer.LayoutModel;
import org.json.JSONException;
import org.json.JSONObject;

public class LayoutsPreference extends ListGroupPreference<LayoutsPreference.Layout>
{
  static final String KEY = "layouts";
  static final List<Layout> DEFAULT = java.util.Arrays.asList(
      (Layout)new NamedLayout("latn_qwerty_en_tr"),
      (Layout)new NamedLayout("arab_minimal"),
      (Layout)new NamedLayout("arab_extended"),
      (Layout)new NamedLayout("latn_minimal"),
      (Layout)new NamedLayout("latn_qwerty_minimal"),
      (Layout)new NamedLayout("jpan_hiragana_minimal"));
  static final ListGroupPreference.Serializer<Layout> SERIALIZER =
    new Serializer();

  /** Text displayed for each layout in the dialog list. */
  String[] _layout_display_names;

  public LayoutsPreference(Context ctx, AttributeSet attrs)
  {
    super(ctx, attrs);
    setKey(KEY);
    Resources res = ctx.getResources();
    _layout_display_names = res.getStringArray(R.array.pref_layout_entries);
  }

  /** Obtained from [res/values/layouts.xml]. */
  static List<String> _unsafe_layout_ids_str = null;
  static TypedArray _unsafe_layout_ids_res = null;

  /** Layout internal names. Contains "system" and "custom". */
  public static List<String> get_layout_names(Resources res)
  {
    if (_unsafe_layout_ids_str == null)
      _unsafe_layout_ids_str = Arrays.asList(
          res.getStringArray(R.array.pref_layout_values));
    return _unsafe_layout_ids_str;
  }

  /** Layout resource id for a layout name. [-1] if not found. */
  public static int layout_id_of_name(Resources res, String name)
  {
    if (_unsafe_layout_ids_res == null)
      _unsafe_layout_ids_res = res.obtainTypedArray(R.array.layout_ids);
    int i = get_layout_names(res).indexOf(name);
    if (i >= 0)
      return _unsafe_layout_ids_res.getResourceId(i, 0);
    return -1;
  }

  /** [null] for the "system" layout. */
  public static List<KeyboardData> load_from_preferences(Resources res, SharedPreferences prefs)
  {
    List<KeyboardData> layouts = new ArrayList<KeyboardData>();
    for (Layout l : load_from_preferences(KEY, prefs, DEFAULT, SERIALIZER))
    {
      if (l instanceof NamedLayout)
        layouts.add(layout_of_string(res, ((NamedLayout)l).name));
      else if (l instanceof CustomLayout)
        layouts.add(((CustomLayout)l).parsed);
      else // instanceof SystemLayout
        layouts.add(null);
    }
    return layouts;
  }

  /** Does not call [prefs.commit()]. */
  public static void save_to_preferences(SharedPreferences.Editor prefs, List<Layout> items)
  {
    save_to_preferences(KEY, prefs, items, SERIALIZER);
  }

  public static KeyboardData layout_of_string(Resources res, String name)
  {
    int id = layout_id_of_name(res, name);
    if (id > 0)
      return KeyboardData.load(res, id);
    // Might happen when the app is downgraded, return the system layout.
    return null;
  }

  @Override
  protected void onSetInitialValue(boolean restoreValue, Object defaultValue)
  {
    super.onSetInitialValue(restoreValue, defaultValue);
    if (_values.size() == 0)
      set_values(new ArrayList<Layout>(DEFAULT), false);
  }

  String label_of_layout(Layout l)
  {
    if (l instanceof NamedLayout)
    {
      String lname = ((NamedLayout)l).name;
      int value_i = get_layout_names(getContext().getResources()).indexOf(lname);
      return value_i < 0 ? lname : _layout_display_names[value_i];
    }
    else if (l instanceof CustomLayout)
    {
      // Use the layout's name if possible
      CustomLayout cl = (CustomLayout)l;
      if (cl.parsed != null && cl.parsed.name != null
          && !cl.parsed.name.equals(""))
        return cl.parsed.name;
      else
        return getContext().getString(R.string.pref_layout_e_custom);
    }
    else // instanceof SystemLayout
      return getContext().getString(R.string.pref_layout_e_system);
  }

  @Override
  String label_of_value(Layout value, int i)
  {
    return getContext().getString(R.string.pref_layouts_item, i + 1,
        label_of_layout(value));
  }

  @Override
  AddButton on_attach_add_button(AddButton prev_btn)
  {
    if (prev_btn == null)
      return new LayoutsAddButton(getContext());
    return prev_btn;
  }

  @Override
  boolean should_allow_remove_item(Layout value)
  {
    return (_values.size() > 1 && !(value instanceof CustomLayout));
  }

  @Override
  ListGroupPreference.Serializer<Layout> get_serializer() { return SERIALIZER; }

  /** List to add or change a layout. [prev] is the layout being changed,
      [null] when adding. */
  void select_dialog(final SelectionCallback callback, final Layout prev)
  {
    final Context ctx = getContext();
    List<HeaderButton> header = new ArrayList<HeaderButton>();
    if (prev instanceof NamedLayout)
      header.add(new HeaderButton(
            ctx.getString(R.string.designer_customise, label_of_layout(prev)),
            new Runnable() { public void run() {
              design_copy(callback, ((NamedLayout)prev).name);
            }}));
    header.add(new HeaderButton(ctx.getString(R.string.designer_new),
          new Runnable() { public void run() { design_new(callback); }}));
    layout_list_dialog(null, header, true, new LayoutPicked() {
      public void on_picked(String name) { on_layout_picked(callback, name); }
    });
  }

  /** Choose what to start from, then open the designer. */
  void design_new(final SelectionCallback callback)
  {
    final Context ctx = getContext();
    List<HeaderButton> header = new ArrayList<HeaderButton>();
    header.add(new HeaderButton(ctx.getString(R.string.designer_start_blank),
          new Runnable() { public void run() {
            LayoutModel m = LayoutModel.blank();
            m.name = ctx.getString(R.string.designer_untitled);
            open_designer(callback, m, true);
          }}));
    layout_list_dialog(ctx.getString(R.string.designer_start_title), header,
        false, new LayoutPicked() {
          public void on_picked(String name) { design_copy(callback, name); }
        });
  }

  /** Open the designer with a copy of a layout bundled with the app. */
  void design_copy(SelectionCallback callback, String name)
  {
    try
    {
      Context ctx = getContext();
      LayoutModel m = LayoutDesigner.load(ctx,
          layout_id_of_name(ctx.getResources(), name));
      m.name = ctx.getString(R.string.designer_copy_name,
          label_of_layout(new NamedLayout(name)));
      open_designer(callback, m, true);
    }
    catch (Exception e)
    {
      Logs.exn("Failed to open layout " + name, e);
    }
  }

  void open_designer(final SelectionCallback callback, LayoutModel m, boolean is_new)
  {
    boolean allow_remove = !is_new && callback.allow_remove() && _values.size() > 1;
    new LayoutDesigner(getContext(), m, is_new, allow_remove,
        new LayoutDesigner.Callback() {
          public void on_save(String xml)
          {
            callback.select(xml == null ? null : CustomLayout.parse(xml));
          }
        }).show();
  }

  static final class HeaderButton
  {
    final String label;
    final Runnable action;
    HeaderButton(String l, Runnable a) { label = l; action = a; }
  }

  interface LayoutPicked { void on_picked(String name); }

  /** List of layouts with a search box on top. [header] are buttons shown
      above the list. [special] is whether to show the "system" and "custom"
      entries. */
  void layout_list_dialog(String title, List<HeaderButton> header,
      final boolean special, final LayoutPicked picked)
  {
    final Context ctx = getContext();
    final AlertDialog[] dialog = new AlertDialog[1];
    final List<Integer> shown = new ArrayList<Integer>();
    final List<String> shown_names = new ArrayList<String>();
    final ArrayAdapter<String> layouts = new ArrayAdapter<String>(ctx,
        android.R.layout.simple_list_item_1, shown_names);
    float d = ctx.getResources().getDisplayMetrics().density;
    android.widget.LinearLayout box = new android.widget.LinearLayout(ctx);
    box.setOrientation(android.widget.LinearLayout.VERTICAL);
    final android.widget.EditText search = new android.widget.EditText(ctx);
    search.setHint(R.string.pref_layouts_search_hint);
    search.setSingleLine(true);
    search.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    android.widget.LinearLayout.LayoutParams lp =
      new android.widget.LinearLayout.LayoutParams(-1, -2);
    lp.setMargins((int)(20 * d), (int)(12 * d), (int)(20 * d), (int)(4 * d));
    for (final HeaderButton h : header)
    {
      android.widget.Button b = new android.widget.Button(ctx);
      b.setText(h.label);
      b.setAllCaps(false);
      b.setOnClickListener(new View.OnClickListener() {
        public void onClick(View _v) { dialog[0].dismiss(); h.action.run(); }
      });
      android.widget.LinearLayout.LayoutParams bp =
        new android.widget.LinearLayout.LayoutParams(-1, -2);
      bp.setMargins((int)(16 * d), (int)(8 * d), (int)(16 * d), 0);
      box.addView(b, bp);
    }
    box.addView(search, lp);
    android.widget.ListView list = new android.widget.ListView(ctx);
    list.setAdapter(layouts);
    box.addView(list, new android.widget.LinearLayout.LayoutParams(-1, -1));
    // Match every word of the query against the display name and the id.
    final List<String> ids = get_layout_names(ctx.getResources());
    final Runnable refresh = new Runnable() {
      public void run()
      {
        String[] words = search.getText().toString().toLowerCase()
          .trim().split("\\s+");
        shown.clear();
        shown_names.clear();
        for (int i = 0; i < _layout_display_names.length; i++)
        {
          String hay = (_layout_display_names[i] + " " + ids.get(i)).toLowerCase();
          boolean ok = special
            || !(ids.get(i).equals("system") || ids.get(i).equals("custom"));
          for (String w : words)
            if (w.length() > 0 && !hay.contains(w)) { ok = false; break; }
          if (ok)
          {
            shown.add(i);
            shown_names.add(_layout_display_names[i]);
          }
        }
        layouts.notifyDataSetChanged();
      }
    };
    refresh.run();
    search.addTextChangedListener(new android.text.TextWatcher() {
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
      public void onTextChanged(CharSequence s, int a, int b, int c) {}
      public void afterTextChanged(android.text.Editable s) { refresh.run(); }
    });
    dialog[0] = new AlertDialog.Builder(ctx).setTitle(title).setView(box).create();
    list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
      public void onItemClick(android.widget.AdapterView<?> parent, View v,
          int pos, long id)
      {
        dialog[0].dismiss();
        picked.on_picked(ids.get(shown.get(pos)));
      }
    });
    dialog[0].show();
  }

  void on_layout_picked(SelectionCallback callback, String name)
  {
    switch (name)
    {
      case "system":
        callback.select(new SystemLayout());
        break;
      case "custom":
        select_custom(callback, read_initial_custom_layout());
        break;
      default:
        callback.select(new NamedLayout(name));
        break;
    }
  }

  /** Dialog for specifying a custom layout. [initial_text] is the layout
      description when modifying a layout. */
  void select_custom(final SelectionCallback callback, String initial_text)
  {
    boolean allow_remove = callback.allow_remove() && _values.size() > 1;
    CustomLayoutEditDialog.show(getContext(), initial_text, allow_remove,
        new CustomLayoutEditDialog.Callback()
        {
          public void select(String text)
          {
            if (text == null)
              callback.select(null);
            else
              callback.select(CustomLayout.parse(text));
          }

          public String validate(String text)
          {
            try
            {
              KeyboardData.load_string_exn(text);
              return null; // Validation passed
            }
            catch (Exception e)
            {
              return e.getMessage();
            }
          }
        });
  }

  /** Called when modifying a layout. Custom layouts behave differently. */
  @Override
  void select(final SelectionCallback callback, Layout prev_layout)
  {
    if (prev_layout instanceof CustomLayout)
    {
      String xml = ((CustomLayout)prev_layout).xml;
      LayoutModel m;
      try { m = LayoutDesigner.load(xml); }
      catch (Exception _e)
      {
        // The layout has a mistake, it can only be fixed as text.
        select_custom(callback, xml);
        return;
      }
      open_designer(callback, m, false);
    }
    else
      select_dialog(callback, prev_layout);
  }

  /** The initial text for the custom layout entry box. The qwerty_us layout is
      a good default and contains a bit of documentation. */
  String read_initial_custom_layout()
  {
    try
    {
      Resources res = getContext().getResources();
      return Utils.read_all_utf8(res.openRawResource(R.raw.latn_qwerty_us));
    }
    catch (Exception _e)
    {
      return "";
    }
  }

  class LayoutsAddButton extends AddButton
  {
    public LayoutsAddButton(Context ctx)
    {
      super(ctx);
      setLayoutResource(R.layout.pref_layouts_add_btn);
    }
  }

  /** A layout selected by the user. The only implementations are
      [NamedLayout], [SystemLayout] and [CustomLayout]. */
  public interface Layout {}

  public static final class SystemLayout implements Layout
  {
    public SystemLayout() {}
  }

  /** The name of a layout defined in [srcs/layouts]. */
  public static final class NamedLayout implements Layout
  {
    public final String name;
    public NamedLayout(String n) { name = n; }
  }

  /** The XML description of a custom layout. */
  public static final class CustomLayout implements Layout
  {
    public final String xml;
    /** Might be null. */
    public final KeyboardData parsed;
    public CustomLayout(String xml_, KeyboardData k) { xml = xml_; parsed = k; }
    public static CustomLayout parse(String xml)
    {
      KeyboardData parsed = null;
      try { parsed = KeyboardData.load_string_exn(xml); }
      catch (Exception e) {}
      return new CustomLayout(xml, parsed);
    }
  }

  /** Named layouts are serialized to strings and custom layouts to JSON
      objects with a [kind] field. */
  public static class Serializer implements ListGroupPreference.Serializer<Layout>
  {
    public Layout load_item(Object obj) throws JSONException
    {
      if (obj instanceof String)
      {
        String name = (String)obj;
        if (name.equals("system"))
          return new SystemLayout();
        return new NamedLayout(name);
      }
      JSONObject obj_ = (JSONObject)obj;
      switch (obj_.getString("kind"))
      {
        case "custom": return CustomLayout.parse(obj_.getString("xml"));
        case "system": default: return new SystemLayout();
      }
    }

    public Object save_item(Layout v) throws JSONException
    {
      if (v instanceof NamedLayout)
        return ((NamedLayout)v).name;
      if (v instanceof CustomLayout)
        return new JSONObject().put("kind", "custom")
          .put("xml", ((CustomLayout)v).xml);
      return new JSONObject().put("kind", "system");
    }
  }
}
