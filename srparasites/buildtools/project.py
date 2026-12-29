"""SRParasites inputs and outputs, independent of the caller's working directory."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2]/'shared'))
from env import *

base = srp_base
work = base/'build'
orig = base/'original/SRParasites-1.12.2v1.9.21.jar'
ref = base/'original/reference/com/dhanantry/scapeandrunparasites'
