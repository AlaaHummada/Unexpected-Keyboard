package juloo.keyboard2;
import org.junit.Test; import org.junit.runner.RunWith;
import org.robolectric.*; import org.robolectric.annotation.GraphicsMode;
import android.graphics.*; import android.os.Looper; import android.view.*; import java.util.*;
import static org.junit.Assert.*; import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = 34, qualifiers = "w411dp-h891dp-night-xhdpi")
public class ScriptShotTest
{
  @Test public void draw_and_type() throws Exception
  {
    Keyboard2 k = Robolectric.buildService(Keyboard2.class).create().get();
    shadowOf(Looper.getMainLooper()).idle();
    java.lang.reflect.Field f = Keyboard2.class.getDeclaredField("_keyboard_layout_view"); f.setAccessible(true);
    Keyboard2View v = (Keyboard2View)f.get(k);
    String[] ids = k.getResources().getStringArray(R.array.pref_layout_values);
    String[] groups = k.getResources().getStringArray(R.array.pref_layout_groups);
    assertEquals(ids.length, groups.length);
    Paint paint = new Paint();
    int n = 0; Set<String> tofu = new TreeSet<String>();
    for (int i = 0; i < ids.length; i++)
    {
      boolean deco = ids[i].equals("arab_decorative") || ids[i].equals("style_dovahzul") || ids[i].startsWith("arab_extended"), st = ids[i].startsWith("style_") && !deco;
      if (!st && !deco && !groups[i].equals("Ancient scripts")) continue;
      KeyboardData kw = juloo.keyboard2.prefs.LayoutsPreference.layout_of_string(k.getResources(), ids[i]);
      assertNotNull(ids[i], kw);
      n++;
      for (KeyboardData.Row r : kw.rows) for (KeyboardData.Key key : r.keys) for (KeyValue kv : key.keys)
      {
        if (kv == null) continue;
        // Every key types text, except for the usual special keys
        boolean txt = kv.getKind() == KeyValue.Kind.Char || kv.getKind() == KeyValue.Kind.String;
        if (txt && !paint.hasGlyph(kv.getString()) && kv.getString().codePointCount(0, kv.getString().length()) == 1)
          tofu.add(ids[i] + ":" + kv.getString());
      }
      if (st)
      {
        KeyModifier.set_modmap(kw.modmap);
        int up = 0;
        Pointers.Modifiers sh = Pointers.Modifiers.EMPTY.with_extra_mod(KeyValue.SHIFT);
        for (KeyboardData.Row r : kw.rows) for (KeyboardData.Key key : r.keys)
        {
          KeyValue c = key.keys[0];
          if (c == null || c.getKind() == KeyValue.Kind.Modifier) continue;
          if (c.getKind() != KeyValue.Kind.Char && c.getKind() != KeyValue.Kind.String) continue;
          KeyValue s = KeyModifier.modify(c, sh);
          String a = java.text.Normalizer.normalize(c.getString(), java.text.Normalizer.Form.NFKC);
          String b = java.text.Normalizer.normalize(s.getString(), java.text.Normalizer.Form.NFKC);
          assertFalse(ids[i] + a, c.getString().equals(s.getString()));
          if (!ids[i].equals("style_small_caps")) assertEquals(a.toUpperCase(Locale.ROOT), b);
          assertTrue(b, b.matches("[A-Z]")); up++;
        }
        assertEquals(26, up);
        KeyModifier.set_modmap(null);
      }
      if (st && !ids[i].matches("style_(fraktur_bold|script_bold|small_caps|fraktur)")) continue;
      v.setKeyboard(LayoutModifier.modify_layout(kw));
      v.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST));
      v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
      juloo.keyboard2.designer.DesignerUiTest.shot(v, "k_" + ids[i]);
    }
    assertEquals("", tofu.toString().replace("[]", ""));
    assertEquals(28, n);
    KeyboardData fu = juloo.keyboard2.prefs.LayoutsPreference.layout_of_string(k.getResources(), "arab_extended_full");
    KeyModifier.set_modmap(fu.modmap); Pointers.Modifiers sh2 = Pointers.Modifiers.EMPTY.with_extra_mod(KeyValue.SHIFT);
    assertEquals("ڱ", KeyModifier.modify(KeyValue.getKeyByName("ڭ"), sh2).getString()); assertEquals("ڪ", KeyModifier.modify(KeyValue.getKeyByName("ك"), sh2).getString());
    KeyModifier.set_modmap(null);
    // Labels: whole marks, and the marks are typed without the dotted circle
    KeyboardData h = juloo.keyboard2.prefs.LayoutsPreference.layout_of_string(k.getResources(), "hebr_biblical");
    Set<String> typed = new HashSet<String>();
    for (KeyboardData.Row r : h.rows) for (KeyboardData.Key key : r.keys) for (KeyValue kv : key.keys)
      if (kv != null) typed.add(out(kv));
    for (int c = 0x591; c <= 0x5C7; c++) assertTrue(Integer.toHexString(c), typed.contains("" + (char)c));
  }
  static String out(KeyValue kv)
  {
    switch (kv.getKind()) {
      case Char: return "" + kv.getChar();
      case Macro: KeyValue[] m = kv.getMacro(); return m.length == 1 ? out(m[0]) : "?";
      default: return kv.getString(); }
  }
}
