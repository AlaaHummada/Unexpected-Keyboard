package juloo.keyboard2;
import org.junit.Test; import org.junit.runner.RunWith;
import org.robolectric.*; import org.robolectric.annotation.*;
import android.graphics.*; import android.os.Looper; import android.view.*; import android.view.inputmethod.*; import android.widget.*;
import static org.junit.Assert.*; import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = 34, qualifiers = "w411dp-h891dp-night-xhdpi")
public class GhostViewShotTest
{
  @Test public void keyboard_service_and_ghost() throws Exception
  {
    Keyboard2 k = Robolectric.buildService(Keyboard2.class).create().get();
    shadowOf(Looper.getMainLooper()).idle();
    final EditText e = new EditText(k);
    java.lang.reflect.Field f = Keyboard2.class.getDeclaredField("_ghost_cursor"); f.setAccessible(true);
    GhostCursorView g = (GhostCursorView)f.get(k);
    assertNotNull(g);
    FrameLayout host = new FrameLayout(k);
    host.addView(g, new FrameLayout.LayoutParams(1, 1));
    host.setBackgroundColor(0xFFFFFFFF);
    g._ghost.start(800, 300, 16);
    CursorAnchorInfo info = new CursorAnchorInfo.Builder().setMatrix(new Matrix()).setInsertionMarkerLocation(100, 100, 135, 145, CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION).build();
    k.onUpdateCursorAnchorInfo(info);
    assertTrue(g._ghost.is_visible());
    assertEquals(100, g._ghost.gx, 0.1f);
    assertTrue(g.drag(60, 10));
    host.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(250, View.MeasureSpec.EXACTLY));
    host.layout(0, 0, 300, 250);
    juloo.keyboard2.designer.DesignerUiTest.shot(host, "g_ghost");
    g.end();
    assertEquals(View.GONE, g.getVisibility());
  }
}
