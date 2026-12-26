package juloo.keyboard2.editor;

import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.view.inputmethod.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
import juloo.keyboard2.R;
import juloo.keyboard2.designer.DesignerUiTest;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-night-xhdpi")
public class EditorUiTest
{
  static final String CODE = "def plant(rows):\n    for i in range(rows):\n        if can_harvest():\n            harvest()  # a long comment that does not fit on one line of the phone\n        move(North)\n\nمرحبا، هذا سطر عربي\nTürkçe satır: ğüşıöç\n";
  static void idle(int ms) { shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS); }
  EditorActivity start(Intent i)
  {
    EditorActivity a = Robolectric.buildActivity(EditorActivity.class, i).setup().get();
    idle(50);
    return a;
  }
  EditorActivity start() { return start(new Intent()); }
  static View root(android.app.Activity a) { return a.getWindow().getDecorView(); }
  static InputConnection conn(CodeEditText t) { return t.onCreateInputConnection(new EditorInfo()); }

  @Test public void screenshots() throws Exception
  {
    EditorActivity a = start();
    EditorPanel p = a._panel;
    p.new_note(CODE);
    p._text.setSelection(60);
    DesignerUiTest.shot(root(a), "a_wrap");
    p._store.prefs.edit().putBoolean("wrap", false).apply(); p.apply_options();
    DesignerUiTest.shot(root(a), "b_nowrap");
    android.text.Layout l = p._text.getLayout();
    int ar = l.getLineForOffset(CODE.indexOf("مرحبا"));
    assertTrue("" + l.getLineLeft(ar), l.getLineLeft(ar) < 5);
    p._text.scrollTo(200, 0);
    DesignerUiTest.shot(root(a), "c_nowrap_scrolled");
    p.show_menu(); DesignerUiTest.shot(root(a), "d_menu");
    p.new_note("Shopping list\nmilk"); p.show_notes(); DesignerUiTest.shot(root(a), "e_notes");
  }

  @Test public void typing_undo_autosave()
  {
    EditorActivity a = start();
    CodeEditText t = a._panel._text;
    InputConnection c = conn(t);
    for (char ch : "    one two".toCharArray()) c.commitText("" + ch, 1);
    c.commitText("\n", 1);
    assertEquals("    one two\n    ", t.getText().toString());
    c.commitText("x", 1);
    assertEquals(2, t._lines.count());
    c.performContextMenuAction(android.R.id.undo); // x
    assertEquals("    one two\n    ", t.getText().toString());
    c.performContextMenuAction(android.R.id.undo); // New line and its indentation
    assertEquals("    one two", t.getText().toString());
    t.undo();
    assertEquals("    one ", t.getText().toString());
    t.redo(); t.redo(); t.redo();
    assertEquals("    one two\n    x", t.getText().toString());
    assertFalse(t.redo());
    c.deleteSurroundingText(1, 0);
    t.undo();
    assertEquals("    one two\n    x", t.getText().toString());
    idle(1000);
    String id = a._panel._id;
    assertEquals("    one two\n    x", a._panel._store.read(id));
    // Another note: undo doesn't bring back the text of this one
    a._panel.new_note("");
    assertFalse(t.undo());
    assertEquals("", t.getText().toString());
    // Empty notes aren't kept
    a._panel.flush();
    assertEquals(1, a._panel._store.list().size());
    a._panel.open(id);
    assertEquals("    one two\n    x", t.getText().toString());
    assertFalse(t.undo());
    // Reopening the app
    a._panel.flush();
    EditorActivity b = start();
    assertEquals("    one two\n    x", b._panel._text.getText().toString());
    // Delete asks first
    b._panel.build_menu();
    b._panel.delete_note();
    assertEquals(0, b._panel._store.list().size());
  }

  @Test public void random_edits_undo_everything()
  {
    EditorActivity a = start();
    CodeEditText t = a._panel._text;
    t.load("hello\n  world\n", 0, null);
    java.util.Random r = new java.util.Random(3);
    String[] ins = {"a", " ", "\n", "bc d", "x\n  y", "ش", "😀"};
    for (int i = 0; i < 400; i++)
    {
      int s = r.nextInt(t.length() + 1), e = Math.min(t.length(), s + r.nextInt(4));
      t.getText().replace(s, e, r.nextInt(3) == 0 ? "" : ins[r.nextInt(ins.length)]);
    }
    String end = t.getText().toString();
    assertEquals(end.split("\n", -1).length, t._lines.count());
    while (t.undo()) {}
    assertEquals("hello\n  world\n", t.getText().toString());
    while (t.redo()) {}
    assertEquals(end, t.getText().toString());
  }

  void wait_io() throws Exception { for (int i = 0; i < 20; i++) { Thread.sleep(25); idle(20); } }

  @Test public void files() throws Exception
  {
    Uri u = Uri.parse("content://test/doc/main.py");
    ShadowContentResolver cr = shadowOf(RuntimeEnvironment.getApplication().getContentResolver());
    cr.registerInputStream(u, new ByteArrayInputStream("a\r\n  b\r\n".getBytes("UTF-8")));
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    cr.registerOutputStream(u, out);
    Intent i = new Intent(Intent.ACTION_VIEW); i.setData(u);
    EditorActivity a = start(i);
    wait_io();
    EditorPanel p = a._panel;
    assertEquals("a\n  b\n", p._text.getText().toString());
    assertEquals("main.py", p._title.getText().toString());
    p._text.append("c");
    assertTrue(p._title.getText().toString().startsWith("●"));
    p.save_to_file();
    wait_io();
    assertEquals("a\r\n  b\r\nc", out.toString("UTF-8")); // Same line endings
    assertEquals("main.py", p._title.getText().toString());
    // Binary files aren't opened
    Uri bin = Uri.parse("content://test/doc/x.bin");
    cr.registerInputStream(bin, new ByteArrayInputStream(new byte[]{ (byte)0xFF, 0, 1 }));
    String before = p._id;
    p.import_file(bin, "x.bin"); wait_io();
    assertEquals(before, p._id);
    // Files of the app itself can't be opened by other apps
    a.open(Uri.parse("file:///data/data/x"), 0); wait_io();
    assertEquals(before, p._id);
  }

  @Test public void shared_text()
  {
    Intent i = new Intent(Intent.ACTION_SEND); i.putExtra(Intent.EXTRA_TEXT, "from another app");
    assertEquals("from another app", start(i)._panel._text.getText().toString());
  }

  @Test public void mini_window() throws Exception
  {
    EditorActivity a = start();
    a._panel.new_note(CODE);
    ShadowSettings.setCanDrawOverlays(false);
    a.toggle_mini(); // Opens the permission
    assertFalse(a.isFinishing());
    assertEquals(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, shadowOf(a).getNextStartedActivity().getAction());
    ShadowSettings.setCanDrawOverlays(true);
    a.toggle_mini();
    idle(100);
    assertTrue(a.isFinishing());
    MiniEditor m = MiniEditor._shown;
    assertNotNull(m);
    WindowManager.LayoutParams lp = m.getWindow().getAttributes();
    assertEquals(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, lp.type);
    assertEquals(CODE, m._panel._text.getText().toString());
    View d = m.getWindow().getDecorView();
    d.measure(View.MeasureSpec.makeMeasureSpec(lp.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(lp.height, View.MeasureSpec.EXACTLY));
    d.layout(0, 0, lp.width, lp.height);
    DesignerUiTest.shot(d, "f_mini");
    // Can't leave the screen
    m.set_geometry(-500, 99999, 10, 99999);
    lp = m.getWindow().getAttributes();
    assertEquals(0, lp.x); assertEquals(0, lp.y);
    assertTrue(lp.width >= m._min_w);
    // Touch outside: the app behind gets the keyboard, text is saved
    m._panel._text.append("END");
    m.onTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_OUTSIDE, 0, 0, 0));
    assertTrue((m.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0);
    assertTrue(m._panel._store.read(m._panel._id).endsWith("END"));
    m.set_focusable(true); idle(300);
    assertTrue((m.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0);
    // The key closes and opens it again
    MiniEditor.toggle(RuntimeEnvironment.getApplication());
    assertNull(MiniEditor._shown);
    MiniEditor.toggle(RuntimeEnvironment.getApplication());
    assertNotNull(MiniEditor._shown);
    MiniEditor._shown.toggle_mini();
    assertNull(MiniEditor._shown);
    EditorActivity b = start();
    assertTrue(b._panel._text.getText().toString().endsWith("END"));
  }

  static void touch(View v, int action, float x, float y)
  {
    MotionEvent e = MotionEvent.obtain(0, 0, action, x, y, 0);
    v.dispatchTouchEvent(e);
  }

  @Test public void hides_on_the_edge() throws Exception
  {
    ShadowSettings.setCanDrawOverlays(true);
    MiniEditor.show(RuntimeEnvironment.getApplication());
    idle(50);
    MiniEditor m = MiniEditor._shown;
    m._panel._text.append("text");
    MiniEditor.Drag d = m.new Drag(false);
    View v = m._panel._title;
    int W = 822;
    // Moving without reaching the edge doesn't hide
    d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 300, 200, 0));
    d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, 600, 260, 0));
    d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, 600, 260, 0));
    assertNull(m._tab);
    assertEquals(0f, m._root.getTranslationX(), 0f);
    // Reaching it then coming back doesn't either
    d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 300, 200, 0));
    d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, W - 5, 260, 0));
    assertEquals(0.5f, m._root.getAlpha(), 0f);
    d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, 400, 260, 0));
    d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, 400, 260, 0));
    assertNull(m._tab);
    assertEquals(1f, m._root.getAlpha(), 0f);
    for (int side = -1; side <= 1; side += 2)
    {
      float x = side < 0 ? 5 : W - 5;
      d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 300, 200, 0));
      d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, x, 400, 0));
      d.onTouch(v, MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, x, 400, 0));
      EdgeTab t = m._tab;
      assertNotNull(t);
      assertEquals(side, t._side);
      assertEquals(View.GONE, m.getWindow().getDecorView().getVisibility());
      assertEquals("text", m._panel._store.read(m._panel._id));
      idle(300);
      t.measure(View.MeasureSpec.makeMeasureSpec(t._lp.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(t._lp.height, View.MeasureSpec.EXACTLY));
      t.layout(0, 0, t._lp.width, t._lp.height);
      DesignerUiTest.shot(t, side < 0 ? "h_tab_left" : "h_tab_right");
      // Move it up and down: stays hidden
      int y = t._lp.y;
      touch(t, MotionEvent.ACTION_DOWN, 20, 20);
      touch(t, MotionEvent.ACTION_MOVE, 20, 220);
      touch(t, MotionEvent.ACTION_UP, 20, 220);
      assertEquals(y + 200, t._lp.y);
      assertNotNull(m._tab);
      // Pushing toward the edge does nothing, pulling or tapping opens
      touch(t, MotionEvent.ACTION_DOWN, 200, 20);
      touch(t, MotionEvent.ACTION_UP, 200 + side * 100, 20);
      assertNotNull(m._tab);
      touch(t, MotionEvent.ACTION_DOWN, 200, 20);
      touch(t, MotionEvent.ACTION_UP, side < 0 ? 300 : 203, 20);
      assertNull(m._tab);
      assertEquals(View.VISIBLE, m.getWindow().getDecorView().getVisibility());
      assertTrue(m._panel._text.getText().toString().equals("text"));
    }
    // The key brings it back instead of closing it
    m.hide_to_edge();
    MiniEditor.toggle(RuntimeEnvironment.getApplication());
    assertSame(m, MiniEditor._shown);
    assertNull(m._tab);
    // Opening fullscreen removes the tab
    m.hide_to_edge();
    EditorActivity a = start();
    assertNull(MiniEditor._shown);
    assertNull(m._tab);
    assertEquals("text", a._panel._text.getText().toString());
  }

  static String fonts(EditorPanel p) { return "" + FontSpan.save(p._text.getText()); }

  @Test public void note_fonts() throws Exception
  {
    EditorActivity a = start();
    EditorPanel p = a._panel;
    String T = "Not all who wander are lost\nسلام عليكم يا صديقي\nplain text here\nspeak friend and enter\n";
    p.new_note(T);
    String id = p._id;
    int ar = T.indexOf("سلام"), el = T.indexOf("speak");
    p.set_font("UnifrakturMaguntia-Book.ttf", 0, 27);
    p.set_font("ArefRuqaa-Regular.ttf", ar, T.indexOf("plain") - 1);
    p.set_font("Tengwar.ttf", el, el + 22);
    assertEquals(3, p._text.getText().getSpans(0, T.length(), FontSpan.class).length);
    // Changing the middle of a part splits it
    p.set_font("Klingon.ttf", 4, 7);
    String f = fonts(p);
    assertTrue(f, f.contains("0,4,\"Unif") && f.contains("4,7,\"Kli") && f.contains("7,27,\"Unif"));
    p.set_font("UnifrakturMaguntia-Book.ttf", 0, 27);
    // Typing at the end of a part continues it, typing before moves it
    p._text.getText().insert(27, "!");
    p._text.getText().insert(0, "X");
    assertTrue(fonts(p), fonts(p).contains("1,29,\"Unif"));
    p._text.undo(); p._text.undo();
    assertEquals(T, p._text.getText().toString());
    // Deleting a part and undoing brings the font back
    String before = fonts(p);
    p._text.getText().delete(el, el + 22);
    p._text.undo();
    assertEquals(before, fonts(p));
    // Also letter by letter
    p._text.setSelection(27); InputConnection ic = conn(p._text);
    for (int i = 0; i < 27; i++) ic.deleteSurroundingText(1, 0);
    while (!p._text.getText().toString().equals(T)) assertTrue(p._text.undo());
    assertEquals(before, fonts(p));
    // Back to the note's font
    p.set_font("", 0, 5); assertTrue(fonts(p), fonts(p).contains("[5,27,")); p.set_font("UnifrakturMaguntia-Book.ttf", 0, 5);
    assertEquals(before, fonts(p));
    DesignerUiTest.shot(root(a), "n_fonts");
    p._text.setSelection(0, 7); p.show_fonts();
    DesignerUiTest.shot(root(a), "n_list"); p.hide_sheet();
    // Saved with the note, not with the others
    String saved = fonts(p);
    p.new_note("other");
    assertEquals("null", fonts(p));
    assertEquals("", p.font_id());
    p.set_font("Voynich.ttf", 0, 0);
    assertEquals("Voynich.ttf", p.font_id());
    p.open(id);
    assertEquals(saved, fonts(p));
    assertEquals("", p.font_id());
    p.flush();
    EditorActivity b = start();
    b._panel.open(id);
    assertEquals(saved, fonts(b._panel));
    // PDF pages
    NotePdf pdf = b._panel.pdf();
    assertEquals(1, pdf.page_count());
    StringBuilder big = new StringBuilder(T); for (int i = 0; i < 300; i++) big.append("line ").append(i).append("\n");
    NotePdf many = new NotePdf(big.toString(), null, 13);
    assertTrue("" + many.page_count(), many.page_count() >= 6);
    android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(NotePdf.WIDTH * 2, 600, android.graphics.Bitmap.Config.ARGB_8888);
    android.graphics.Canvas cv = new android.graphics.Canvas(bm); cv.drawColor(-1); cv.scale(2, 2); pdf.draw_page(cv, 0);
    FileOutputStream o = new FileOutputStream("build/shots/n_pdf.jpg"); bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, o); o.close();
    // Every line is on exactly one page
    for (int i = 0; i < many.page_count(); i++) assertTrue(many._pages.get(i) < many._pages.get(i + 1));
    assertEquals("Not all who wander are lost.pdf", b._panel.pdf_name());
    try { ByteArrayOutputStream out = new ByteArrayOutputStream(); pdf.write(out); System.out.println("PDFSIZE " + out.size()); new FileOutputStream("build/shots/n.pdf").write(out.toByteArray()); }
    catch (Throwable e) { System.out.println("PDFSIZE unsupported " + e); }
    // Font of the keys follows the cursor
    CodeEditText t = b._panel._text;
    t.setSelection(5); assertEquals("UnifrakturMaguntia-Book.ttf", juloo.keyboard2.art.KeysFont.get());
    t.setSelection(27); assertEquals("UnifrakturMaguntia-Book.ttf", juloo.keyboard2.art.KeysFont.get());
    t.setSelection(28); assertEquals("", juloo.keyboard2.art.KeysFont.get());
    t.setSelection(ar + 2); assertEquals("ArefRuqaa-Regular.ttf", juloo.keyboard2.art.KeysFont.get());
    t.setSelection(el, el + 5); assertEquals("Tengwar.ttf", juloo.keyboard2.art.KeysFont.get());
    // What's typed is really in that font: at the end, over a selection, after deleting everything
    for (int[] r : new int[][]{ {27,27}, {el,el+5}, {el,el+22}, {28,28}, {ar,ar} }) {
      t.setSelection(r[0], r[1]); String want = juloo.keyboard2.art.KeysFont.get();
      conn(t).commitText("ab", 1);
      String got = FontSpan.typing(t.getText(), r[0], r[0] + 1);
      assertEquals(r[0] + "-" + r[1], want, got == null ? "" : got);
      t.undo(); }
    t.setSelection(el, el + 22); InputConnection dc = conn(t); dc.commitText("", 1);
    String after = juloo.keyboard2.art.KeysFont.get(); dc.commitText("x", 1);
    String gg = FontSpan.typing(t.getText(), el, el + 1); assertEquals(after, gg == null ? "" : gg);
    while (!t.getText().toString().equals(T)) t.undo();
    b._panel.set_font("Klingon.ttf", 0, 0); assertEquals("Klingon.ttf", juloo.keyboard2.art.KeysFont.get());
    EditorInfo ei = new EditorInfo(); t.onCreateInputConnection(ei); assertEquals(juloo.keyboard2.art.KeysFont.IME_OPTION, ei.privateImeOptions);
    // Deleting removes everything
    b._panel.delete_note();
    assertFalse(b._panel._store.prefs.contains("fonts_" + id));
  }

  static void pick(EditorPanel p, String label)
  {
    java.util.ArrayList<View> v = new java.util.ArrayList<View>(); p._sheet.findViewsWithText(v, label, View.FIND_VIEWS_WITH_TEXT);
    assertFalse(label, v.isEmpty());
    View x = v.get(v.size() - 1); while (!x.isClickable()) x = (View)x.getParent(); x.performClick();
  }
  static void type(EditorPanel p, String s) { for (char c : s.toCharArray()) conn(p._text).commitText("" + c, 1); }

  @Test public void write_in_many_fonts() throws Exception
  {
    EditorActivity a = start(); EditorPanel p = a._panel; p.new_note("");
    type(p, "Plain ");
    p.show_fonts(); pick(p, "Fraktur"); assertEquals("UnifrakturMaguntia-Book.ttf", juloo.keyboard2.art.KeysFont.get()); type(p, "gothic\n");
    p.show_fonts(); pick(p, "Tengwar"); type(p, "elvish ");
    p.show_fonts(); pick(p, "Klingon"); type(p, "qapla ");
    p.show_fonts(); pick(p, p.getContext().getString(R.string.editor_font_default)); assertEquals("", juloo.keyboard2.art.KeysFont.get()); type(p, "normal again\n");
    p.show_fonts(); pick(p, "Ruqaa"); type(p, "سلام");
    String want = "[6,13,\"UnifrakturMaguntia-Book.ttf\",13,20,\"Tengwar.ttf\",20,26,\"Klingon.ttf\",39,43,\"ArefRuqaa-Regular.ttf\"]";
    assertEquals(want, fonts(p));
    DesignerUiTest.shot(root(a), "n_many");
    p.show_fonts(); DesignerUiTest.shot(root(a), "n_list"); p.hide_sheet();
    // In the middle of an other font, then moving away cancels the choice
    p._text.setSelection(16); p.show_fonts(); pick(p, "Voynich"); type(p, "xy"); assertTrue(fonts(p), fonts(p).contains("13,16,\"Teng") && fonts(p).contains("16,18,\"Voy") && fonts(p).contains("18,22,\"Teng"));
    p._text.undo(); assertEquals(want, fonts(p));
    p._text.setSelection(3); p.show_fonts(); pick(p, "Klingon"); p._text.setSelection(4); p._text.setSelection(3); assertEquals("", juloo.keyboard2.art.KeysFont.get());
    type(p, "z"); p._text.undo(); assertEquals(want, fonts(p));
    // Default font inside a part
    p._text.setSelection(9); p.show_fonts(); pick(p, p.getContext().getString(R.string.editor_font_default)); type(p, "ab"); assertTrue(fonts(p), fonts(p).contains("[6,9,\"Unif") && fonts(p).contains("11,15,\"Unif"));
    p._text.undo(); 
    // A corrected word keeps its font: the keyboard deletes it and writes an other
    p._text.setSelection(26); conn(p._text).deleteSurroundingText(6, 0); conn(p._text).commitText("batlh ", 1); assertTrue(fonts(p), fonts(p).contains("20,26,\"Kling") && fonts(p).contains("13,20,\"Teng"));
    // A selection, from the menu next to copy; then the whole note
    p._text.setSelection(0, 5); p.show_fonts(); pick(p, "Cirth"); assertTrue(fonts(p), fonts(p).startsWith("[0,5,\"Cirth"));
    p.flush(); String saved = fonts(p), id = p._id; EditorActivity b = start(); b._panel.open(id); assertEquals(saved, fonts(b._panel));
    p.show_fonts(); pick(p, p.getContext().getString(R.string.editor_font_whole)); pick(p, "Fraktur"); assertEquals("null", fonts(p)); assertEquals("UnifrakturMaguntia-Book.ttf", p.font_id());
    // Random typing in random fonts: every letter is in the font that the keys showed
    java.util.Random r = new java.util.Random(5); String[] F = {"", "Klingon.ttf", "Tengwar.ttf", "UnifrakturMaguntia-Book.ttf", "Dni.ttf"};
    p.new_note("start");
    for (int i = 0; i < 1500; i++) {
      int n = p._text.length();
      switch (r.nextInt(6)) {
        case 0: p._text.setSelection(r.nextInt(n + 1)); break;
        case 1: int x = r.nextInt(n + 1), y = Math.min(n, x + r.nextInt(4)); p._text.setSelection(x, y); break;
        case 2: p.set_next_font(F[r.nextInt(5)]); break;
        case 3: conn(p._text).deleteSurroundingText(1, 0); break;
        default:
          String k = juloo.keyboard2.art.KeysFont.get(); int at = p._text.getSelectionStart(); type(p, "q");
          assertTrue(i + " " + k + " " + fonts(p), FontSpan.is(p._text.getText(), at, at + 1, k.equals("") ? null : k)); }
    }
  }
}
