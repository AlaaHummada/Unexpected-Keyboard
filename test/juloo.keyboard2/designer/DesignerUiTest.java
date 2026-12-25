package juloo.keyboard2.designer;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.ListView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;
import juloo.keyboard2.KeyboardData;
import juloo.keyboard2.R;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-night-xhdpi")
public class DesignerUiTest
{
  Activity act;
  String saved = "unset";

  public static void shot(View v, String name) throws Exception
  {
    shadowOf(Looper.getMainLooper()).idle();
    Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(b));
    new File("build/shots").mkdirs();
    FileOutputStream o = new FileOutputStream("build/shots/" + name + ".jpg");
    b.compress(Bitmap.CompressFormat.JPEG, 70, o);
    o.close();
  }

  @Before
  public void setup()
  {
    act = Robolectric.buildActivity(Activity.class).create().start().resume().visible().get();
  }

  LayoutDesigner open(LayoutModel m, boolean is_new)
  {
    LayoutDesigner d = new LayoutDesigner(act, m, is_new, true,
        new LayoutDesigner.Callback() { public void on_save(String x) { saved = x; } });
    d.show();
    shadowOf(Looper.getMainLooper()).idle();
    return d;
  }

  LayoutModel en_tr() throws Exception
  {
    return LayoutDesigner.load(act, R.xml.latn_qwerty_en_tr);
  }

  long t0;
  void ev(View v, int action, float x, float y)
  {
    long now = SystemClock.uptimeMillis();
    if (action == MotionEvent.ACTION_DOWN) t0 = now;
    MotionEvent e = MotionEvent.obtain(t0, now, action, x, y, 0);
    v.dispatchTouchEvent(e);
    e.recycle();
  }
  void idle(int ms) { shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS); }
  void tap(View v, float x, float y)
  {
    ev(v, MotionEvent.ACTION_DOWN, x, y); idle(40); ev(v, MotionEvent.ACTION_UP, x, y); idle(40);
  }
  static String row(LayoutModel m, int r)
  {
    StringBuilder s = new StringBuilder();
    for (LayoutModel.Key k : m.rows.get(r).keys) s.append(k.v[0]).append(' ');
    return s.toString().trim();
  }

  @Test public void phone() throws Exception
  {
    LayoutDesigner d = open(en_tr(), false);
    RectF g = d._canvas.key_rect(1, 4);
    tap(d._canvas, g.centerX(), g.centerY());
    assertEquals("g", d.key().v[0]);
    shot(d.getWindow().getDecorView(), "1_phone");
    assertFalse(d.is_modified());
  }

  @Test @Config(sdk = 34, qualifiers = "w411dp-h891dp-notnight-xhdpi")
  public void phone_light_arabic() throws Exception
  {
    LayoutDesigner d = open(LayoutDesigner.load(act, R.xml.arab_extended), false);
    RectF g = d._canvas.key_rect(1, 4);
    tap(d._canvas, g.centerX(), g.centerY());
    shot(d.getWindow().getDecorView(), "2_phone_light");
  }

  @Test @Config(sdk = 34, qualifiers = "w1100dp-h720dp-land-night-mdpi")
  public void tablet() throws Exception
  {
    LayoutDesigner d = open(LayoutDesigner.load(act, R.xml.latn_qwerty_minimal), false);
    d._canvas.select(1, 2);
    shot(d.getWindow().getDecorView(), "3_tablet");
  }

  @Test public void drag_resize_undo_save() throws Exception
  {
    LayoutDesigner d = open(en_tr(), false);
    CanvasView c = d._canvas;
    String orig = d._m.to_xml();
    // Hold q and drop it after r
    RectF q = c.key_rect(0, 0), r = c.key_rect(0, 3);
    ev(c, MotionEvent.ACTION_DOWN, q.centerX(), q.centerY());
    idle(400);
    assertEquals(CanvasView.DRAGGING, c._state);
    ev(c, MotionEvent.ACTION_MOVE, r.right - 4, r.centerY());
    shot(d.getWindow().getDecorView(), "4_drag");
    ev(c, MotionEvent.ACTION_UP, r.right - 4, r.centerY());
    assertEquals("w e r q t y u i o p", row(d._m, 0));
    assertEquals("q", d.key().v[0]); // Still selected
    // To the second row
    RectF a = c.key_rect(1, 0); q = c.key_rect(0, 3);
    ev(c, MotionEvent.ACTION_DOWN, q.centerX(), q.centerY()); idle(400);
    ev(c, MotionEvent.ACTION_MOVE, a.left + 2, a.centerY());
    ev(c, MotionEvent.ACTION_UP, a.left + 2, a.centerY());
    assertEquals("w e r t y u i o p", row(d._m, 0));
    assertTrue(row(d._m, 1).startsWith("q a s"));
    // Resize
    float w0 = d.key().width;
    RectF h = c.handle_rect();
    float ux = c._ux;
    ev(c, MotionEvent.ACTION_DOWN, h.centerX(), h.centerY());
    ev(c, MotionEvent.ACTION_MOVE, h.centerX() + ux * 0.5f, h.centerY());
    ev(c, MotionEvent.ACTION_MOVE, h.centerX() + ux, h.centerY());
    ev(c, MotionEvent.ACTION_UP, h.centerX() + ux, h.centerY());
    assertEquals(w0 + 1f, d.key().width, 0.051f);
    // A resize is a single undo step
    assertEquals(3, d._undo.size());
    d.undo(d._undo, d._redo); assertEquals(w0, d.key().width, 0.001f);
    d.undo(d._undo, d._redo); d.undo(d._undo, d._redo);
    assertEquals(orig, d._m.to_xml());
    assertFalse(d.is_modified());
    d.undo(d._redo, d._undo);
    assertEquals("w e r q t y u i o p", row(d._m, 0));
    d.save();
    assertFalse(d.isShowing());
    assertNotNull(KeyboardData.load_string_exn(saved));
    assertTrue(saved.contains("ş"));
  }

  @Test public void scrolling_does_not_edit() throws Exception
  {
    LayoutDesigner d = open(en_tr(), false);
    RectF q = d._canvas.key_rect(0, 5);
    ev(d._canvas, MotionEvent.ACTION_DOWN, q.centerX(), q.centerY());
    ev(d._canvas, MotionEvent.ACTION_MOVE, q.centerX(), q.centerY() + 200);
    idle(500);
    ev(d._canvas, MotionEvent.ACTION_UP, q.centerX(), q.centerY() + 200);
    assertFalse(d.is_modified());
    assertEquals(0, d._canvas._col);
  }

  @Test public void pick_keys() throws Exception
  {
    LayoutDesigner d = open(en_tr(), false);
    d._canvas.select(1, 1); // s
    RectF ne = d._pad.cell(2);
    tap(d._pad, ne.centerX(), ne.centerY());
    AlertDialog p = (AlertDialog)ShadowDialog.getLatestDialog();
    assertNotSame(d, p);
    shot(p.getWindow().getDecorView(), "5_picker");
    EditText in = find(p.getWindow().getDecorView(), EditText.class);
    ListView l = find(p.getWindow().getDecorView(), ListView.class);
    in.setText("copy");
    shot(p.getWindow().getDecorView(), "6_picker_search");
    // First line types the word, the special key is below
    KeyPicker.Item it = (KeyPicker.Item)l.getAdapter().getItem(0);
    assertEquals("copy", LayoutModel.text_of(it.key));
    // On a screen as short as when the keyboard is open, the list is shorter
    // but isn't cut.
    View box = (View)l.getParent();
    box.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.AT_MOST));
    assertTrue(l.getMeasuredHeight() > 100 && l.getMeasuredHeight() < 500);
    int copies = 0;
    for (int i = 0; i < l.getAdapter().getCount(); i++)
      if ("copy".equals(((KeyPicker.Item)l.getAdapter().getItem(i)).key)) copies++;
    assertEquals(1, copies);
    int pos = -1;
    for (int i = 0; i < l.getAdapter().getCount(); i++)
      if ("copy".equals(((KeyPicker.Item)l.getAdapter().getItem(i)).key)) pos = i;
    assertTrue(pos > 0);
    l.performItemClick(null, pos, pos);
    assertFalse(p.isShowing());
    assertEquals("copy", d.key().v[2]);
    // Swap by dragging
    RectF c = d._pad.cell(4);
    ev(d._pad, MotionEvent.ACTION_DOWN, ne.centerX(), ne.centerY()); idle(400);
    ev(d._pad, MotionEvent.ACTION_MOVE, c.centerX(), c.centerY());
    ev(d._pad, MotionEvent.ACTION_UP, c.centerX(), c.centerY());
    assertEquals("copy", d.key().v[0]);
    assertEquals("s", d.key().v[2]);
  }

  static <T> T find(View v, Class<T> c)
  {
    if (c.isInstance(v)) return c.cast(v);
    if (v instanceof android.view.ViewGroup)
      for (int i = 0; i < ((android.view.ViewGroup)v).getChildCount(); i++)
      {
        T r = find(((android.view.ViewGroup)v).getChildAt(i), c);
        if (r != null) return r;
      }
    return null;
  }

  @Test public void every_action() throws Exception
  {
    LayoutDesigner d = open(LayoutModel.blank(), true);
    d.pick_mapping("shift"); // Blank key: only a message
    d.add_key(0); d.add_key(1); d.add_row(0); d.add_row(1);
    d.move_row(1); d.move_row(-1); d.move_row(-1); d.move_row(-1);
    d.embed_bottom_row();
    assertFalse(d._m.bottom_row);
    assertTrue(d._m.has_key("space"));
    assertEquals(d._m.keys_width(), d._m.rows.get(d._m.rows.size() - 1).width(), 0.01f);
    shot(d.getWindow().getDecorView(), "7_blank_embedded");
    for (int i = 0; i < 20; i++) d.delete_row();
    assertEquals(1, d._m.rows.size());
    d.show_options();
    shot(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "8_options");
    ShadowDialog.getLatestDialog().dismiss();
    d.pick_style(); ShadowDialog.getLatestDialog().dismiss();
    d.edit_as_text(); ShadowDialog.getLatestDialog().dismiss();
    d.pick_circle(); ShadowDialog.getLatestDialog().dismiss();
    d.save(); // Warns about missing keys
    assertEquals("unset", saved);
    AlertDialog w = (AlertDialog)ShadowDialog.getLatestDialog();
    w.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
    idle(50);
    assertNotNull(KeyboardData.load_string_exn(saved));
  }

  @Test public void back_asks_before_discarding() throws Exception
  {
    LayoutDesigner d = open(en_tr(), false);
    d.onBackPressed();
    assertFalse(d.isShowing()); // Nothing to lose
    d = open(en_tr(), false);
    d.add_key(1);
    d.onBackPressed();
    assertTrue(d.isShowing());
    ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
    idle(50);
    assertFalse(d.isShowing());
    assertEquals("unset", saved);
  }

  /** Every bundled layout opens, and is the same when saved. */
  @Test public void bundled_resources() throws Exception
  {
    android.content.res.TypedArray ids = act.getResources().obtainTypedArray(R.array.layout_ids);
    int n = 0;
    for (int i = 0; i < ids.length(); i++)
    {
      int id = ids.getResourceId(i, 0);
      if (id <= 0) continue;
      KeyboardData o = KeyboardData.load(act.getResources(), id);
      LayoutModel m = LayoutDesigner.load(act, id);
      KeyboardData k = KeyboardData.load_string_exn(m.to_xml());
      assertEquals(o.rows.size(), k.rows.size());
      for (int r = 0; r < o.rows.size(); r++)
        for (int c = 0; c < o.rows.get(r).keys.size(); c++)
          for (int j = 0; j < 9; j++)
            assertEquals(o.name, o.rows.get(r).keys.get(c).keys[j], k.rows.get(r).keys.get(c).keys[j]);
      n++;
    }
    assertTrue(n > 50);
  }

  @Test public void catalog_keys_exist()
  {
    for (String[] k : KeyCatalog.KEYS)
      if (k.length == 2 && k[0].length() > 1)
        assertNotNull(k[0], juloo.keyboard2.KeyValue.getSpecialKeyByName(k[0]));
  }
}
