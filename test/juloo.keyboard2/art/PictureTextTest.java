package juloo.keyboard2.art;
import org.junit.Test; import org.junit.runner.RunWith;
import org.robolectric.*; import org.robolectric.annotation.GraphicsMode;
import android.content.Context; import android.graphics.*; import android.net.Uri; import android.os.Looper; import android.view.*; import java.io.*; import java.util.*;
import juloo.keyboard2.*; import juloo.keyboard2.designer.DesignerUiTest;
import static org.junit.Assert.*; import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = 34, qualifiers = "w411dp-h891dp-night-xhdpi")
public class PictureTextTest
{
  static void png(Bitmap b, String n) throws Exception
  {
    new File("build/shots").mkdirs();
    FileOutputStream o = new FileOutputStream("build/shots/" + n + ".jpg"); b.compress(Bitmap.CompressFormat.JPEG, 80, o); o.close();
  }
  /** The text doesn't touch the edges. */
  static void check_margins(Bitmap b, String n)
  {
    int bg = b.getPixel(0, 0), ink = 0;
    for (int x = 0; x < b.getWidth(); x++) { assertEquals(n + " top", bg, b.getPixel(x, 0)); assertEquals(n + " bottom", bg, b.getPixel(x, b.getHeight() - 1)); }
    for (int y = 0; y < b.getHeight(); y++) { assertEquals(n + " left", bg, b.getPixel(0, y)); assertEquals(n + " right", bg, b.getPixel(b.getWidth() - 1, y)); }
    for (int x = 0; x < b.getWidth(); x += 3) for (int y = 0; y < b.getHeight(); y += 3) if (b.getPixel(x, y) != bg) ink++;
    assertTrue(n + " empty", ink > 100);
  }

  @Test public void every_font() throws Exception
  {
    Context c = RuntimeEnvironment.getApplication();
    int i = 0;
    for (Fonts.Font f : Fonts.list(c))
    {
      Typeface t = Fonts.get(c, f.id);
      assertNotNull(f.id, t);
      Bitmap b = TextPicture.draw(f.sample != null ? (f.id.startsWith("Voy") ? "daiin chedy qokeedy" : f.id.startsWith("Kli") ? "tlhIngan Hol" : "not all who wander are lost") : f.id.startsWith("Unif") ? "Winter is coming" : "أهلاً يا علاء", t, i);
      check_margins(b, f.id);
      png(b, "p_" + (char)('a' + i++));
    }
    assertEquals(18, i);
    StringBuilder s = new StringBuilder(); for (int j = 0; j < 200; j++) s.append("كلمة ");
    Bitmap b = TextPicture.draw(s.toString(), null, 1);
    assertTrue(b.getWidth() <= 1080 && b.getHeight() <= 2400);
    TextPicture.draw("supercalifragilisticexpialidocioussupercalifragilistic", null, 1);
    TextPicture.draw("x", null, 5);
  }

  @Test public void import_fonts() throws Exception
  {
    Context c = RuntimeEnvironment.getApplication();
    byte[] font = Utils.read_all_bytes(c.getAssets().open("fonts/Blaka-Regular.ttf"));
    Uri u = Uri.parse("content://t/a"), bad = Uri.parse("content://t/b"), broken = Uri.parse("content://t/c");
    shadowOf(c.getContentResolver()).registerInputStream(u, new ByteArrayInputStream(font));
    shadowOf(c.getContentResolver()).registerInputStream(bad, new ByteArrayInputStream("hello, not a font".getBytes()));
    String id = Fonts.add(c, u, "../../Dovahzul_v2.ttf");
    assertNotNull(id);
    Fonts.Font f = Fonts.list(c).get(0);
    assertTrue(f.imported); assertEquals(id, f.id); assertEquals("Dovahzul v2", f.name);
    assertNotNull(Fonts.get(c, id));
    assertTrue(new File(c.getFilesDir(), "fonts").listFiles().length == 1);
    assertNull(Fonts.add(c, bad, "x.ttf"));
    assertEquals(19, Fonts.list(c).size());
    Fonts.delete(c, id);
    assertEquals(18, Fonts.list(c).size());
    assertNull(Fonts.get(c, id));
    // From an archive
    ByteArrayOutputStream zb = new ByteArrayOutputStream();
    java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(zb);
    for (String[] e : new String[][]{ {"readme.txt", "hi"}, {"__MACOSX/._dragon.ttf", "junk"}, {"../../fonts/Dragon Alphabet.TTF", null}, {"x.otf", "junk"} })
    { z.putNextEntry(new java.util.zip.ZipEntry(e[0])); z.write(e[1] == null ? font : e[1].getBytes()); z.closeEntry(); }
    z.close();
    Uri zu = Uri.parse("content://t/z"), ez = Uri.parse("content://t/ez");
    shadowOf(c.getContentResolver()).registerInputStream(zu, new ByteArrayInputStream(zb.toByteArray()));
    assertEquals("file:Dragon Alphabet.TTF", Fonts.add(c, zu, "dragon.zip"));
    assertNotNull(Fonts.get(c, "file:Dragon Alphabet.TTF"));
    zb.reset(); z = new java.util.zip.ZipOutputStream(zb); z.putNextEntry(new java.util.zip.ZipEntry("a.txt")); z.write(1); z.close();
    shadowOf(c.getContentResolver()).registerInputStream(ez, new ByteArrayInputStream(zb.toByteArray()));
    assertNull(Fonts.add(c, ez, "e.zip"));
    assertEquals(1, new File(c.getFilesDir(), "fonts").listFiles().length);
  }

  @Test public void panel() throws Exception
  {
    Keyboard2 k = Robolectric.buildService(Keyboard2.class).create().get();
    shadowOf(Looper.getMainLooper()).idle();
    java.lang.reflect.Field f = Keyboard2.class.getDeclaredField("_keyboard_container_view"); f.setAccessible(true);
    ViewGroup c = (ViewGroup)f.get(k);
    android.app.Activity act = Robolectric.buildActivity(android.app.Activity.class).setup().get();
    android.widget.FrameLayout root = new android.widget.FrameLayout(act);
    root.addView(c, new android.widget.FrameLayout.LayoutParams(-1, -2));
    act.setContentView(root);
    Keyboard2View kv = (Keyboard2View)c.findViewById(R.id.keyboard_view);
    kv.setKeyboard(LayoutModifier.modify_layout(juloo.keyboard2.prefs.LayoutsPreference.layout_of_string(k.getResources(), "arab_extended")));
    java.lang.reflect.Field h = Keyboard2.class.getDeclaredField("_keyeventhandler"); h.setAccessible(true);
    KeyEventHandler handler = (KeyEventHandler)h.get(k);
    PictureTextView p = (PictureTextView)c.findViewById(R.id.picture_text);
    handler.key_up(KeyValue.getKeyByName("picture_text"), Pointers.Modifiers.EMPTY);
    assertTrue(p.is_open());
    shadowOf(Looper.getMainLooper()).idle();
    DesignerUiTest.shot(c, "q_empty");
    for (char ch : "سلام".toCharArray()) handler.key_up(KeyValue.getKeyByName("" + ch), Pointers.Modifiers.EMPTY);
    handler.key_up(KeyValue.getKeyByName("space"), Pointers.Modifiers.EMPTY);
    for (char ch : "عليكم".toCharArray()) handler.key_up(KeyValue.getKeyByName("" + ch), Pointers.Modifiers.EMPTY);
    assertEquals("سلام عليكم", p._text.toString());
    assertNotNull(p._bitmap);
    shadowOf(Looper.getMainLooper()).idle();
    DesignerUiTest.shot(c, "q_ruqaa");
    // Opening the signs closes it, the text is kept
    handler.key_up(KeyValue.getKeyByName("sign_picker"), Pointers.Modifiers.EMPTY);
    assertFalse(p.is_open());
    final List<Object> sent = new ArrayList<Object>();
    p.open(new PictureTextView.Callback() {
      public void insert_text(String s) { sent.add(s); } public void send_picture(Bitmap b) { sent.add(b); }
      public void set_keys_font(Typeface t) { sent.add("font"); } public void import_font() { sent.add("import"); } });
    assertEquals("سلام عليكم", p._text.toString());
    sent.clear();
    p.send();
    assertTrue(sent.get(0) instanceof Bitmap);
    assertEquals(0, p._text.length());
    p.send(); assertEquals(1, sent.size()); // Nothing to send
    p.handle_key(KeyValue.getKeyByName("a")); p.handle_key(KeyValue.getKeyByName("enter")); p.handle_key(KeyValue.getKeyByName("backspace"));
    assertEquals("a", p._text.toString());
    p.handle_key(KeyValue.getKeyByName("backspace")); assertTrue(p.handle_key(KeyValue.getKeyByName("backspace")));
    p._fonts.getChildAt(0).performClick(); assertEquals("import", sent.get(sent.size() - 1));
    p._fonts.getChildAt(9).performClick(); assertEquals("UnifrakturMaguntia-Book.ttf", p._font);
    p.close();
    // Without an app to receive it, the picture is shared
    handler.key_up(KeyValue.getKeyByName("picture_text"), Pointers.Modifiers.EMPTY);
    kv.setKeyboard(LayoutModifier.modify_layout(juloo.keyboard2.prefs.LayoutsPreference.layout_of_string(k.getResources(), "latn_qwerty_en_tr")));
    for (char ch : "Dovah".toCharArray()) handler.key_up(KeyValue.getKeyByName("" + ch), Pointers.Modifiers.EMPTY);
    shadowOf(Looper.getMainLooper()).idle();
    DesignerUiTest.shot(c, "q_fraktur");
    Uri u = TextPicture.save(RuntimeEnvironment.getApplication(), p._bitmap);
    assertEquals("content", u.getScheme()); assertTrue(u.getAuthority().endsWith(".pictures"));
    for (int j = 0; j < 30; j++) TextPicture.save(RuntimeEnvironment.getApplication(), p._bitmap);
    assertTrue(new File(RuntimeEnvironment.getApplication().getCacheDir(), "pictures").listFiles().length <= 21);
    p._font = "Tengwar.ttf"; p.refresh_fonts(); p.refresh(); p._callback.set_keys_font(p.typeface());
    ((android.widget.HorizontalScrollView)p._fonts.getParent()).scrollTo(p._fonts.getChildAt(10).getLeft() - 20, 0);
    shadowOf(Looper.getMainLooper()).idle(); ((android.widget.HorizontalScrollView)p._fonts.getParent()).scrollTo(p._fonts.getChildAt(10).getLeft() - 20, 0);
    DesignerUiTest.shot(c, "q_tengwar");
    p.send();
    android.content.Intent i = shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
    assertNotNull(i); assertEquals(android.content.Intent.ACTION_CHOOSER, i.getAction());
    p.close();
  }

  static Object label_font(Keyboard2View v) throws Exception { java.lang.reflect.Field f = Keyboard2View.class.getDeclaredField("_label_font"); f.setAccessible(true); return f.get(v); }

  @Test public void editor_keys_font() throws Exception
  {
    org.robolectric.android.controller.ServiceController<Keyboard2> ctl = Robolectric.buildService(Keyboard2.class).create();
    Keyboard2 k = ctl.get(); shadowOf(Looper.getMainLooper()).idle();
    java.lang.reflect.Field f = Keyboard2.class.getDeclaredField("_keyboard_container_view"); f.setAccessible(true);
    ViewGroup c = (ViewGroup)f.get(k);
    Keyboard2View kv = (Keyboard2View)c.findViewById(R.id.keyboard_view);
    java.lang.reflect.Field fi = android.inputmethodservice.InputMethodService.class.getDeclaredField("mInputEditorInfo"); fi.setAccessible(true);
    java.lang.reflect.Field fs = android.inputmethodservice.InputMethodService.class.getDeclaredField("mInputStarted"); fs.setAccessible(true);
    android.view.inputmethod.EditorInfo e = new android.view.inputmethod.EditorInfo();
    e.packageName = k.getPackageName(); e.privateImeOptions = KeysFont.IME_OPTION;
    fi.set(k, e);
    KeysFont.set("Tengwar.ttf");
    assertSame(Fonts.get(k, "Tengwar.ttf"), label_font(kv));
    android.app.Activity act = Robolectric.buildActivity(android.app.Activity.class).setup().get();
    android.widget.FrameLayout root = new android.widget.FrameLayout(act); root.addView(c, new android.widget.FrameLayout.LayoutParams(-1, -2)); act.setContentView(root);
    kv.setKeyboard(LayoutModifier.modify_layout(juloo.keyboard2.prefs.LayoutsPreference.layout_of_string(k.getResources(), "latn_qwerty_en_tr")));
    shadowOf(Looper.getMainLooper()).idle(); DesignerUiTest.shot(c, "n_keys");
    // The calligraphy panel has priority, then the editor's font is back
    cb(k).set_keys_font(Fonts.get(k, "Klingon.ttf")); assertSame(Fonts.get(k, "Klingon.ttf"), label_font(kv));
    cb(k).set_keys_font(null); assertSame(Fonts.get(k, "Tengwar.ttf"), label_font(kv));
    // Other apps have normal keys
    e.packageName = "com.whatsapp"; e.privateImeOptions = null; up(k); assertNull(label_font(kv));
    e.packageName = k.getPackageName(); e.privateImeOptions = KeysFont.IME_OPTION; KeysFont.set(""); assertNull(label_font(kv));
    ctl.destroy(); KeysFont.set("Dni.ttf"); KeysFont.set("");
  }
  static PictureTextView.Callback cb(Keyboard2 k) throws Exception { java.lang.reflect.Field f = Keyboard2.class.getDeclaredField("_picture_text_callback"); f.setAccessible(true); return (PictureTextView.Callback)f.get(k); }
  static void up(Keyboard2 k) throws Exception { java.lang.reflect.Method m = Keyboard2.class.getDeclaredMethod("update_keys_font"); m.setAccessible(true); m.invoke(k); }
}
