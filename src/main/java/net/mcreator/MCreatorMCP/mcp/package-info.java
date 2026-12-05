/**
 * Transport-neutral MCP protocol layer.
 *
 * <p>This package intentionally knows how the Model Context Protocol is framed
 * and routed, but not how individual MCreator operations are implemented.
 * {@link net.mcreator.MCreatorMCP.mcp.McpServer} owns protocol state and tool
 * registration; {@link net.mcreator.MCreatorMCP.mcp.McpHttpTransport} and
 * {@link net.mcreator.MCreatorMCP.mcp.McpStdioTransport} only move JSON-RPC
 * messages between clients and that server.</p>
 *
 * <p>{@link net.mcreator.MCreatorMCP.mcp.McpElementPropertyApplier} is the
 * exception that bridges protocol-level JSON into MCreator domain objects. Its
 * reflection and normalization logic exists because MCP clients use friendly
 * JSON names while MCreator generator templates expect exact field types,
 * legacy data-list keys, and sometimes concrete blockstate subtypes.</p>
 */
package net.mcreator.MCreatorMCP.mcp;
