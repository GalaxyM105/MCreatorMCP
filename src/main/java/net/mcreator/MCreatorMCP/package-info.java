/**
 * MCreatorMCP plugin implementation.
 *
 * <p><b>MCP</b> means Model Context Protocol: a JSON-RPC protocol that lets an
 * AI/editor client call named tools and read structured resources. This plugin
 * embeds an MCP server inside MCreator, so those tools operate directly on the
 * open MCreator workspace instead of talking to a separate modding process.</p>
 *
 * <p>The main request path is:</p>
 * <ol>
 *   <li>{@link net.mcreator.MCreatorMCP.MCreatorMCP} starts HTTP/stdin transports
 *       when MCreator or a workspace loads.</li>
 *   <li>{@link net.mcreator.MCreatorMCP.mcp.McpServer} parses and routes MCP
 *       requests such as {@code tools/call}.</li>
 *   <li>{@link net.mcreator.MCreatorMCP.MCPToolsService} registers the tools and
 *       delegates larger feature areas to the {@code Mcp*ToolsService} classes.</li>
 *   <li>{@link net.mcreator.MCreatorMCP.mcp.McpElementPropertyApplier} converts
 *       JSON properties into MCreator {@code GeneratableElement} fields.</li>
 * </ol>
 *
 * <p>Important MCreator terms used throughout this package: a <b>workspace</b>
 * is one mod project; a <b>mod element</b> is one user-created item/block/entity/
 * procedure/etc.; a <b>generatable element</b> is the data object MCreator's
 * generator turns into Java, JSON, and assets; a <b>generator mapping</b> maps
 * MCreator data-list names to Minecraft/NeoForge registry names.</p>
 *
 * <p>Swing note: MCreator is a Swing application. The <b>EDT</b> (Event Dispatch
 * Thread) is the thread that owns Swing UI state. Code that opens workspace
 * windows or mutates UI-backed workspace state is deliberately serialized onto
 * the EDT; do not move those calls onto arbitrary MCP request threads.</p>
 */
package net.mcreator.MCreatorMCP;
