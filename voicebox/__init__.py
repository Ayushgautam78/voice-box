"""Voice Box: text to speech and voice cloning on your own computer."""
from .audio import Tone
from .engine import Problem, VoiceBox

__version__ = "1.0.0"
__all__ = ["VoiceBox", "Tone", "Problem"]
