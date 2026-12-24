package juloo.keyboard2.designer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import juloo.keyboard2.KeyValue;
import org.xmlpull.v1.XmlPullParser;

/** An editable keyboard layout. Unlike [KeyboardData], which it mirrors, it is
    mutable and remembers keys by the name used in the layout description, so
    that it can be written back. Independent from the Android views. */
public final class LayoutModel
{
  /** Attribute name of each of the 9 positions of a key, in the order used by
      [KeyboardData.Key]:
        1 7 2
        5 0 6
        3 8 4 */
  static final String[] DIRS =
    new String[]{ "c", "nw", "ne", "sw", "se", "w", "e", "n", "s" };

  public static final float MIN_WIDTH = 0.25f;
  public static final float MAX_WIDTH = 15f;
  public static final float MIN_HEIGHT = 0.5f;
  public static final float MAX_HEIGHT = 3f;

  public static final class Key
  {
    /** Name of the key at each position, [null] if empty. Might start with
        "loc ". */
    public final String[] v = new String[9];
    public String anticircle = null;
    public String indication = null;
    /** [null], "action" or "space_bar". */
    public String role = null;
    public float width = 1f;
    /** Empty space on the left. */
    public float shift = 0f;

    public Key() {}
    public Key(String center) { v[0] = center; }

    public Key copy()
    {
      Key k = new Key();
      System.arraycopy(v, 0, k.v, 0, v.length);
      k.anticircle = anticircle;
      k.indication = indication;
      k.role = role;
      k.width = width;
      k.shift = shift;
      return k;
    }
  }

  public static final class Row
  {
    public final List<Key> keys = new ArrayList<Key>();
    public float height = 1f;
    /** Empty space on the top. */
    public float shift = 0f;

    public Row copy()
    {
      Row r = new Row();
      for (Key k : keys)
        r.keys.add(k.copy());
      r.height = height;
      r.shift = shift;
      return r;
    }

    /** Total width, including the gaps. */
    public float width()
    {
      float w = 0f;
      for (Key k : keys)
        w += k.width + k.shift;
      return w;
    }

    /** Multiply the width of the keys like [KeyboardData.Row.updateWidth]. */
    void scale_to(float target)
    {
      float w = width();
      if (w <= 0f)
        return;
      for (Key k : keys)
        k.width *= target / w;
    }
  }

  /** Changes what a key gives while a modifier is on. */
  public static final class Mapping
  {
    /** "shift", "fn" or "ctrl". */
    public final String mod;
    public final String a;
    public final String b;
    public Mapping(String m, String a_, String b_) { mod = m; a = a_; b = b_; }
  }

  public String name = null;
  public String script = null;
  public String numpad_script = null;
  public boolean bottom_row = true;
  public boolean embedded_number_row = false;
  public boolean locale_extra_keys = true;
  /** Explicit width of the layout, 0 if not set. */
  public float width = 0f;
  public final List<Row> rows = new ArrayList<Row>();
  public final List<Mapping> modmap = new ArrayList<Mapping>();

  public LayoutModel copy()
  {
    LayoutModel m = new LayoutModel();
    m.name = name;
    m.script = script;
    m.numpad_script = numpad_script;
    m.bottom_row = bottom_row;
    m.embedded_number_row = embedded_number_row;
    m.locale_extra_keys = locale_extra_keys;
    m.width = width;
    for (Row r : rows)
      m.rows.add(r.copy());
    m.modmap.addAll(modmap); // Immutable elements
    return m;
  }

  /** Width of the widest row, like [KeyboardData.keysWidth]. */
  public float keys_width()
  {
    float w = 1f;
    for (Row r : rows)
      w = Math.max(w, r.width());
    return Math.max(w, width);
  }

  /** Three rows of ten blank keys, to start from scratch. */
  public static LayoutModel blank()
  {
    LayoutModel m = new LayoutModel();
    for (int r = 0; r < 3; r++)
    {
      Row row = new Row();
      for (int c = 0; c < 10; c++)
        row.keys.add(new Key());
      m.rows.add(row);
    }
    Key b = m.rows.get(2).keys.get(9);
    b.v[0] = "backspace";
    b.role = "action";
    return m;
  }

  /** Editing operations */

  public void add_key(int r, int c, Key k)
  {
    rows.get(r).keys.add(c, k);
  }

  /** Remove a key, and its row when it was the last one. There's always at
      least one key left. */
  public void remove_key(int r, int c)
  {
    rows.get(r).keys.remove(c);
    drop_empty_row(r);
  }

  private void drop_empty_row(int r)
  {
    if (!rows.get(r).keys.isEmpty())
      return;
    if (rows.size() > 1)
      rows.remove(r);
    else
      rows.get(r).keys.add(new Key());
  }

  /** Move a key so that it's inserted before the key currently at [r2], [c2]
      ([c2] might be one past the last key). Returns the new position as
      {row, column}. */
  public int[] move_key(int r, int c, int r2, int c2)
  {
    Key k = rows.get(r).keys.remove(c);
    if (r == r2 && c2 > c)
      c2--;
    rows.get(r2).keys.add(c2, k);
    if (rows.get(r).keys.isEmpty())
    {
      rows.remove(r);
      if (r2 > r)
        r2--;
    }
    return new int[]{ r2, c2 };
  }

  /** Move a key alone into a new row inserted at [r2]. */
  public int[] move_key_to_new_row(int r, int c, int r2)
  {
    if (rows.get(r).keys.size() == 1)
      return new int[]{ r, c }; // Already alone in its row
    Key k = rows.get(r).keys.remove(c);
    Row row = new Row();
    row.keys.add(k);
    rows.add(r2, row);
    return new int[]{ r2, 0 };
  }

  /** Change the width of the keys so that the row is as wide as the widest
      row. */
  public void fill_row(int r)
  {
    Row row = rows.get(r);
    float others = 0f;
    for (int i = 0; i < rows.size(); i++)
      if (i != r)
        others = Math.max(others, rows.get(i).width());
    if (others <= 0f)
      return;
    float gaps = 0f, w = 0f;
    for (Key k : row.keys) { gaps += k.shift; w += k.width; }
    if (others - gaps <= 0f || w <= 0f)
      return;
    for (Key k : row.keys)
      k.width *= (others - gaps) / w;
  }

  /** What [key] gives with the modifier, [null] if it isn't customised. */
  public String get_mapping(String mod, String key)
  {
    if (key == null)
      return null;
    KeyValue kv = KeyValue.getKeyByName(strip_loc(key));
    String res = null;
    for (Mapping m : modmap)
      if (m.mod.equals(mod) && KeyValue.getKeyByName(m.a).equals(kv))
        res = m.b; // The last one wins
    return res;
  }

  /** [b] can be [null] to remove the customisation. */
  public void set_mapping(String mod, String key, String b)
  {
    key = strip_loc(key);
    KeyValue kv = KeyValue.getKeyByName(key);
    for (int i = modmap.size() - 1; i >= 0; i--)
      if (modmap.get(i).mod.equals(mod)
          && KeyValue.getKeyByName(modmap.get(i).a).equals(kv))
        modmap.remove(i);
    if (b != null)
      modmap.add(new Mapping(mod, key, b));
  }

  /** Whether a key is present anywhere on the rows. */
  public boolean has_key(String key_name)
  {
    KeyValue kv = KeyValue.getKeyByName(key_name);
    for (Row r : rows)
      for (Key k : r.keys)
        for (String s : k.v)
          if (s != null && KeyValue.getKeyByName(strip_loc(s)).equals(kv))
            return true;
    return false;
  }

  /** Replace the standard bottom row by the same keys in an editable row. */
  public void embed_bottom_row(Row row)
  {
    Row r = row.copy();
    r.scale_to(keys_width());
    rows.add(r);
    bottom_row = false;
  }

  /** Key names */

  public static String strip_loc(String s)
  {
    return s.startsWith("loc ") ? s.substring(4) : s;
  }

  /** Name of a key that types exactly [text], even when it is also the name of
      a special key ("shift") or uses the syntax for them ("a:b"). [label] is
      printed on the key instead of the text, might be [null]. */
  public static String encode_text(String text, String label)
  {
    if (label != null && label.length() > 0 && !label.equals(text))
      return with_label(text, label);
    KeyValue kv = KeyValue.getKeyByName(text);
    switch (kv.getKind())
    {
      case Hangul_initial: // These compose, better than plain characters
      case Hangul_medial:
        return text;
    }
    if (!text.startsWith("loc ") && text.equals(plain_text(kv)))
      return text;
    if (text.indexOf('\\') < 0)
      return ":str:'" + text.replace("'", "\\'") + "'";
    return with_label(text, text);
  }

  private static String with_label(String text, String label)
  {
    // ':' ends the label, use the look-alike "ratio" character.
    return label.replace(':', '\u2236') + ":'"
      + text.replace("\\", "\\\\").replace("'", "\\'") + "'";
  }

  /** Text typed by the key when it's shown as is, [null] otherwise. */
  static String plain_text(KeyValue kv)
  {
    switch (kv.getKind())
    {
      case Char:
        String c = String.valueOf(kv.getChar());
        return c.equals(kv.getString()) ? c : null;
      case String:
        return kv.getString();
      default: return null;
    }
  }

  /** Text typed by the key named [key], [null] if it isn't a text key. */
  public static String text_of(String key)
  {
    KeyValue kv = KeyValue.getKeyByName(strip_loc(key));
    switch (kv.getKind())
    {
      case Char: return String.valueOf(kv.getChar());
      case String: return kv.getString();
      case Macro:
        KeyValue[] ks = kv.getMacro();
        return (ks.length == 1) ? plain_text(ks[0]) : null;
      default: return null;
    }
  }

  /** Reading */

  /** Read a layout. The parser must be at the start of the document. Works
      with the layouts bundled as resources and with text. The layout must be
      valid, see [KeyboardData.load_string_exn]. */
  public static LayoutModel parse(XmlPullParser p) throws Exception
  {
    LayoutModel m = new LayoutModel();
    Row row = null;
    boolean in_modmap = false;
    boolean found = false;
    float row_scale = 0f;
    int ev;
    while ((ev = p.next()) != XmlPullParser.END_DOCUMENT)
    {
      if (ev == XmlPullParser.END_TAG)
      {
        if (p.getName().equals("modmap"))
          in_modmap = false;
        else if (p.getName().equals("row") && row != null)
        {
          // Rows without keys take no space.
          if (row.keys.isEmpty())
            m.rows.remove(row);
          else if (row_scale > 0f)
            row.scale_to(row_scale);
          row = null;
        }
        continue;
      }
      if (ev != XmlPullParser.START_TAG)
        continue;
      String tag = p.getName();
      if (in_modmap)
        m.modmap.add(new Mapping(tag, attr(p, "a"), attr(p, "b")));
      else if (tag.equals("keyboard"))
      {
        found = true;
        m.name = attr(p, "name");
        m.script = attr(p, "script");
        m.numpad_script = attr(p, "numpad_script");
        m.bottom_row = attr_bool(p, "bottom_row", true);
        m.embedded_number_row = attr_bool(p, "embedded_number_row", false);
        m.locale_extra_keys = attr_bool(p, "locale_extra_keys", true);
        m.width = attr_float(p, "width", 0f);
      }
      else if (tag.equals("modmap"))
        in_modmap = true;
      else if (tag.equals("row"))
      {
        found = true;
        row = new Row();
        row.height = Math.max(MIN_HEIGHT, attr_float(p, "height", 1f));
        row.shift = Math.max(0f, attr_float(p, "shift", 0f));
        row_scale = attr_float(p, "scale", 0f);
        m.rows.add(row);
      }
      else if (tag.equals("key") && row != null)
        row.keys.add(parse_key(p));
    }
    if (!found)
      throw new Exception("Expected tag <keyboard>");
    if (m.rows.isEmpty())
    {
      Row r = new Row();
      r.keys.add(new Key());
      m.rows.add(r);
    }
    return m;
  }

  private static Key parse_key(XmlPullParser p)
  {
    Key k = new Key();
    for (int i = 0; i < 9; i++)
    {
      k.v[i] = attr(p, "key" + i);
      if (k.v[i] == null)
        k.v[i] = attr(p, DIRS[i]);
    }
    k.anticircle = attr(p, "anticircle");
    k.indication = attr(p, "indication");
    k.role = attr(p, "role");
    k.width = Math.max(0f, attr_float(p, "width", 1f));
    k.shift = Math.max(0f, attr_float(p, "shift", 0f));
    return k;
  }

  private static String attr(XmlPullParser p, String n)
  {
    return p.getAttributeValue(null, n);
  }

  private static float attr_float(XmlPullParser p, String n, float def)
  {
    String s = attr(p, n);
    return (s == null) ? def : Float.parseFloat(s);
  }

  private static boolean attr_bool(XmlPullParser p, String n, boolean def)
  {
    String s = attr(p, n);
    return (s == null) ? def : s.equals("true");
  }

  /** Writing */

  public String to_xml()
  {
    StringBuilder o = new StringBuilder();
    o.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<keyboard");
    put(o, "name", name);
    put(o, "script", non_empty(script));
    put(o, "numpad_script", non_empty(numpad_script));
    if (!bottom_row) put(o, "bottom_row", "false");
    if (embedded_number_row) put(o, "embedded_number_row", "true");
    if (!locale_extra_keys) put(o, "locale_extra_keys", "false");
    if (width > 0f) put(o, "width", num(keys_width()));
    o.append(">\n");
    if (!modmap.isEmpty())
    {
      o.append("  <modmap>\n");
      for (Mapping m : modmap)
      {
        o.append("    <").append(m.mod);
        put(o, "a", m.a);
        put(o, "b", m.b);
        o.append("/>\n");
      }
      o.append("  </modmap>\n");
    }
    for (Row r : rows)
    {
      o.append("  <row");
      if (r.height != 1f) put(o, "height", num(r.height));
      if (r.shift != 0f) put(o, "shift", num(r.shift));
      o.append(">\n");
      for (Key k : r.keys)
      {
        o.append("    <key");
        if (k.width != 1f) put(o, "width", num(k.width));
        if (k.shift != 0f) put(o, "shift", num(k.shift));
        put(o, "role", k.role);
        for (int i = 0; i < 9; i++)
          put(o, DIRS[i], k.v[i]);
        put(o, "anticircle", k.anticircle);
        put(o, "indication", k.indication);
        o.append("/>\n");
      }
      o.append("  </row>\n");
    }
    o.append("</keyboard>\n");
    return o.toString();
  }

  private static String non_empty(String s)
  {
    return (s == null || s.length() == 0) ? null : s;
  }

  /** Write an attribute, nothing if [val] is [null]. */
  private static void put(StringBuilder o, String attr, String val)
  {
    if (val == null)
      return;
    o.append(' ').append(attr).append("=\"");
    for (int i = 0; i < val.length(); i++)
    {
      char c = val.charAt(i);
      switch (c)
      {
        case '&': o.append("&amp;"); break;
        case '<': o.append("&lt;"); break;
        case '>': o.append("&gt;"); break;
        case '"': o.append("&quot;"); break;
        // Would be read as a space otherwise
        case '\n': o.append("&#10;"); break;
        case '\t': o.append("&#9;"); break;
        case '\r': o.append("&#13;"); break;
        default: o.append(c); break;
      }
    }
    o.append('"');
  }

  /** Shortest form of a number, always with a dot whatever the locale. */
  public static String num(float f)
  {
    String s = String.format(Locale.ROOT, "%.3f", f);
    int e = s.length();
    while (s.charAt(e - 1) == '0')
      e--;
    if (s.charAt(e - 1) == '.')
      e--;
    return s.substring(0, e);
  }
}
