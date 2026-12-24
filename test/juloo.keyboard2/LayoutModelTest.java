package juloo.keyboard2;

import java.io.File;
import java.io.FileInputStream;
import java.io.StringReader;
import java.util.Arrays;
import juloo.keyboard2.designer.LayoutModel;
import org.junit.Test;
import org.kxml2.io.KXmlParser;
import org.xmlpull.v1.XmlPullParser;
import static org.junit.Assert.*;

public class LayoutModelTest
{
  static XmlPullParser parser(String s) throws Exception
  {
    KXmlParser p = new KXmlParser();
    p.setInput(new StringReader(s));
    return p;
  }

  static LayoutModel model(String s) throws Exception
  {
    return LayoutModel.parse(parser(s));
  }

  static KeyboardData data(String s) throws Exception
  {
    return KeyboardData.parse_keyboard(parser(s));
  }

  static void assert_same(String what, KeyboardData a, KeyboardData b)
  {
    assertEquals(what, a.name, b.name);
    assertEquals(what, a.script, b.script);
    assertEquals(what, a.numpad_script, b.numpad_script);
    assertEquals(what, a.bottom_row, b.bottom_row);
    assertEquals(what, a.embedded_number_row, b.embedded_number_row);
    assertEquals(what, a.locale_extra_keys, b.locale_extra_keys);
    assertEquals(what, a.keysWidth, b.keysWidth, 0.02f);
    assertEquals(what, a.keysHeight, b.keysHeight, 0.02f);
    assertEquals(what, a.rows.size(), b.rows.size());
    for (int r = 0; r < a.rows.size(); r++)
    {
      KeyboardData.Row ra = a.rows.get(r), rb = b.rows.get(r);
      assertEquals(what, ra.height, rb.height, 0.001f);
      assertEquals(what, ra.shift, rb.shift, 0.001f);
      assertEquals(what, ra.keys.size(), rb.keys.size());
      for (int c = 0; c < ra.keys.size(); c++)
      {
        KeyboardData.Key ka = ra.keys.get(c), kb = rb.keys.get(c);
        String w = what + " row " + r + " key " + c;
        assertEquals(w, ka.width, kb.width, 0.001f);
        assertEquals(w, ka.shift, kb.shift, 0.001f);
        assertEquals(w, ka.role, kb.role);
        assertEquals(w, ka.indication, kb.indication);
        assertEquals(w, ka.anticircle, kb.anticircle);
        for (int i = 0; i < 9; i++)
        {
          assertEquals(w + " dir " + i, ka.keys[i], kb.keys[i]);
          assertEquals(w + " loc " + i,
              ka.keyHasFlag(i, KeyboardData.Key.F_LOC),
              kb.keyHasFlag(i, KeyboardData.Key.F_LOC));
        }
      }
    }
  }

  /** Opening and saving any bundled layout doesn't change it. */
  @Test
  public void bundled_layouts_roundtrip() throws Exception
  {
    File[] fs = new File("srcs/layouts").listFiles();
    int n = 0;
    for (File f : fs)
    {
      if (!f.getName().endsWith(".xml"))
        continue;
      String src = Utils.read_all_utf8(new FileInputStream(f));
      LayoutModel m = model(src);
      String out = m.to_xml();
      assert_same(f.getName(), data(src), data(out));
      LayoutModel m2 = model(out);
      assertEquals(f.getName(), m.modmap.size(), m2.modmap.size());
      for (int i = 0; i < m.modmap.size(); i++)
      {
        assertEquals(m.modmap.get(i).a, m2.modmap.get(i).a);
        assertEquals(m.modmap.get(i).b, m2.modmap.get(i).b);
        assertEquals(m.modmap.get(i).mod, m2.modmap.get(i).mod);
      }
      assertEquals(f.getName(), out, m2.to_xml()); // Stable
      n++;
    }
    assertTrue(n > 50);
  }

  /** A key made by the designer types exactly the text that was entered. */
  @Test
  public void encode_text() throws Exception
  {
    for (String t : new String[]{
        "a", "hello", "shift", "backspace", "a:b", "http://x.y", ":", "::",
        ":)", "'", "it's", "\\", "\\t", "\\?", "?", "#", "@", "b(", "loc x",
        "loc tab", "a\\b'c:d", "\"<&>", "سلام", "لا", "😀", "ş", " ", "a b",
        "x,y", "line\nbreak" })
    {
      LayoutModel m = LayoutModel.blank();
      m.rows.get(0).keys.get(0).v[0] = LayoutModel.encode_text(t, null);
      KeyboardData.Key k = data(m.to_xml()).rows.get(0).keys.get(0);
      assertFalse(t, k.keyHasFlag(0, KeyboardData.Key.F_LOC));
      KeyValue kv = k.keys[0];
      if (kv.getKind() == KeyValue.Kind.Macro)
      {
        assertEquals(1, kv.getMacro().length);
        kv = kv.getMacro()[0];
      }
      if (t.length() == 1)
        assertEquals(KeyValue.Kind.Char, kv.getKind());
      else
        assertEquals(t, KeyValue.Kind.String, kv.getKind());
      assertEquals(t, t.length() == 1 ? String.valueOf(kv.getChar())
          : kv.getString());
      assertEquals(t, LayoutModel.text_of(m.rows.get(0).keys.get(0).v[0]));
    }
  }

  @Test
  public void encode_label() throws Exception
  {
    String n = LayoutModel.encode_text("me@mail.com", "mail");
    assertEquals("mail", KeyValue.getKeyByName(n).getString());
    assertEquals("me@mail.com", LayoutModel.text_of(n));
    n = LayoutModel.encode_text("it's\\", "a:b");
    assertEquals("a\u2236b", KeyValue.getKeyByName(n).getString());
    assertEquals("it's\\", LayoutModel.text_of(n));
  }

  static LayoutModel abc() throws Exception
  {
    return model("<keyboard><row><key c='a'/><key c='b'/><key c='c'/></row>"
        + "<row><key c='d'/></row></keyboard>");
  }

  static String centers(LayoutModel m)
  {
    StringBuilder s = new StringBuilder();
    for (LayoutModel.Row r : m.rows)
    {
      if (s.length() > 0) s.append('/');
      for (LayoutModel.Key k : r.keys) s.append(k.v[0]);
    }
    return s.toString();
  }

  @Test
  public void move_keys() throws Exception
  {
    LayoutModel m = abc();
    assertArrayEquals(new int[]{0, 2}, m.move_key(0, 0, 0, 3));
    assertEquals("bca/d", centers(m));
    m = abc();
    assertArrayEquals(new int[]{0, 0}, m.move_key(0, 2, 0, 0));
    assertEquals("cab/d", centers(m));
    m = abc();
    assertArrayEquals(new int[]{0, 1}, m.move_key(0, 1, 0, 1)); // No-op
    assertArrayEquals(new int[]{0, 1}, m.move_key(0, 1, 0, 2)); // No-op
    assertEquals("abc/d", centers(m));
    m = abc();
    assertArrayEquals(new int[]{1, 1}, m.move_key(0, 0, 1, 1));
    assertEquals("bc/da", centers(m));
    // The last key of a row takes the row with it
    m = abc();
    assertArrayEquals(new int[]{0, 1}, m.move_key(1, 0, 0, 1));
    assertEquals("adbc", centers(m));
    m = abc();
    m.move_key_to_new_row(0, 1, 2);
    assertEquals("ac/d/b", centers(m));
    m.move_key_to_new_row(0, 0, 0);
    assertEquals("a/c/d/b", centers(m));
  }

  @Test
  public void move_from_an_earlier_single_key_row() throws Exception
  {
    LayoutModel m = model("<keyboard><row><key c='x'/></row>"
        + "<row><key c='a'/><key c='b'/></row></keyboard>");
    assertArrayEquals(new int[]{0, 1}, m.move_key(0, 0, 1, 1));
    assertEquals("axb", centers(m));
  }

  @Test
  public void remove_keys() throws Exception
  {
    LayoutModel m = abc();
    m.remove_key(1, 0);
    assertEquals("abc", centers(m));
    m.remove_key(0, 0); m.remove_key(0, 0); m.remove_key(0, 0);
    assertEquals(1, m.rows.size());
    assertEquals(1, m.rows.get(0).keys.size()); // Never empty
  }

  @Test
  public void mappings() throws Exception
  {
    LayoutModel m = abc();
    assertNull(m.get_mapping("shift", "a"));
    m.set_mapping("shift", "a", "1");
    m.set_mapping("shift", "a", "2");
    m.set_mapping("fn", "a", "3");
    assertEquals("2", m.get_mapping("shift", "a"));
    assertEquals("3", m.get_mapping("fn", "loc a"));
    LayoutModel n = model(m.to_xml());
    assertEquals("2", n.get_mapping("shift", "a"));
    Modmap mm = data(m.to_xml()).modmap;
    assertEquals(KeyValue.getKeyByName("2"),
        mm.get(Modmap.M.Shift, KeyValue.getKeyByName("a")));
    m.set_mapping("shift", "a", null);
    assertNull(m.get_mapping("shift", "a"));
    assertEquals("3", m.get_mapping("fn", "a"));
  }

  @Test
  public void fill_row() throws Exception
  {
    LayoutModel m = abc();
    m.rows.get(1).keys.get(0).shift = 0.5f;
    m.fill_row(1);
    assertEquals(3f, m.rows.get(1).width(), 0.001f);
    assertEquals(0.5f, m.rows.get(1).keys.get(0).shift, 0.001f);
  }

  @Test
  public void copies_are_independent() throws Exception
  {
    LayoutModel m = abc();
    String before = m.to_xml();
    LayoutModel n = m.copy();
    assertEquals(before, n.to_xml());
    n.rows.get(0).keys.get(0).v[0] = "z";
    n.rows.get(0).height = 2f;
    n.set_mapping("shift", "b", "x");
    n.remove_key(1, 0);
    assertEquals(before, m.to_xml());
  }

  @Test
  public void numbers()
  {
    assertEquals("1", LayoutModel.num(1f));
    assertEquals("1.67", LayoutModel.num(1.67f));
    assertEquals("0.5", LayoutModel.num(0.5f));
    assertEquals("10", LayoutModel.num(10f));
    assertEquals("0", LayoutModel.num(0f));
  }
}
