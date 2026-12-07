package net.mcreator.MCreatorMCP.mcp;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class McpHttpTransportTest {

    @Test
    public void testBrowserOriginRules() {
        assertTrue(McpHttpTransport.isOriginAllowed(null), "non-browser clients without Origin are allowed");
        assertTrue(McpHttpTransport.isOriginAllowed(""), "blank Origin is treated like no Origin");
        assertTrue(McpHttpTransport.isOriginAllowed("http://localhost:5175"), "localhost browser origin is allowed");
        assertTrue(McpHttpTransport.isOriginAllowed("https://127.0.0.1:5175"), "IPv4 loopback browser origin is allowed");
        assertTrue(McpHttpTransport.isOriginAllowed("http://[::1]:5175"), "IPv6 loopback browser origin is allowed");

        assertFalse(McpHttpTransport.isOriginAllowed("http://evil.example"), "remote browser origin is rejected");
        assertFalse(McpHttpTransport.isOriginAllowed("https://localhost.evil.example"), "lookalike host is rejected");
        assertFalse(McpHttpTransport.isOriginAllowed("not a uri"), "malformed Origin is rejected");
    }
}
