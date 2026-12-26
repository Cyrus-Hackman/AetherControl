"""PyInstaller entry point for AetherControl Desktop Server."""
import sys
from aether_server.main import main

if __name__ == "__main__":
    sys.exit(main())
