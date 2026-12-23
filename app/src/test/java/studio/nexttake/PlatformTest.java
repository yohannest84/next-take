package studio.nexttake;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class PlatformTest {
    @Test public void runtime() { assertNotNull(RuntimeEnvironment.getApplication()); }
}
