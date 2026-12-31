package moe.matsuri.nb4a;

import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class SingBoxOptionsTest {
    @Test public void serializesNestedOutboundWithoutRecursion() {
        SingBoxOptions.MyOptions options = new SingBoxOptions.MyOptions();
        SingBoxOptions.SelectorOutboundOptions selector = new SingBoxOptions.SelectorOutboundOptions();
        selector.default_ = "A";
        selector.outbounds = Arrays.asList("A", "B");
        options.outbounds = Arrays.asList(selector);
        List<?> outbounds = (List<?>) options.asMap().get("outbounds");
        Map<?, ?> first = (Map<?, ?>) outbounds.get(0);
        assertEquals("A", first.get("default"));
        assertEquals(selector.outbounds, first.get("outbounds"));
        assertFalse(first.containsKey("_hack_config_map"));
    }

    @Test public void keepsCustomOptionsAndIntegerValues() {
        SingBoxOptions.MyOptions options = new SingBoxOptions.MyOptions();
        options.outbounds = Arrays.asList(new SingBoxOptions.CustomSingBoxOption(
                "{\"type\":\"socks\",\"server_port\":1080}"));
        List<?> outbounds = (List<?>) options.asMap().get("outbounds");
        Map<?, ?> first = (Map<?, ?>) outbounds.get(0);
        assertEquals("socks", first.get("type"));
        assertEquals(1080L, first.get("server_port"));
    }
}
