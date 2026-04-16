#!/usr/bin/env python3
"""A minimal local MCP server for smoke testing stdio integration."""

from __future__ import annotations

from datetime import datetime

from mcp.server.fastmcp import FastMCP


mcp = FastMCP("demo-local")


@mcp.tool()
def ping(message: str = "hello") -> str:
    """Return a simple pong response."""
    return f"pong: {message}"


@mcp.tool()
def now() -> str:
    """Return current local time in ISO format."""
    return datetime.now().isoformat(timespec="seconds")


if __name__ == "__main__":
    mcp.run()
