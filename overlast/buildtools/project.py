"""OverLast inputs and outputs. The only dependency on SRP is its published JAR."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2]/'shared'))
from env import *

base = addon_base
work = base/'build'
original = base/'original/OverLast-1.12.2-0.2.9B12.jar'
