# ADK 2.0 Agent Team for Bolão dos Véi (google/adk-python)
# Run locally with:
#   $env:GEMINI_API_KEY = "your-key"
#   adk web
import os
from typing import Literal
from pydantic import BaseModel, Field
from google.adk.agents import LlmAgent, ParallelAgent, SequentialAgent, LoopAgent

if not os.environ.get("GEMINI_API_KEY"):
    raise RuntimeError("Set GEMINI_API_KEY in your environment before running adk web.")

STABLE_RULES = """
STABLE RULES — BOLÃO DOS VÉI (keep at top for implicit prompt caching):
- NEVER break: auth/prediction persistence (AppRepository.kt), calculatePredictionPoints (Models.kt),
  local-timezone ESPN fetching, cross-platform Android/iOS/Node.js room & chat sync, or clean APK build.
- NEVER edit files outside declared OWNS paths. NEVER send thinking_budget.
- Proof commands: gradle.bat assembleDebug | node --check server/server.js.
""".strip()


class GoldfishVerdict(BaseModel):
    verdict: Literal["PASS", "REJECT", "ESCALATE"]
    round_number: int = Field(ge=1, le=2)
    checked_files: list[str]
    command_last_20_lines: str
    blocking_issues: list[str] = Field(default_factory=list)


elephant_planner = LlmAgent(
    name="elephant_coordinator",
    model="gemini-4-neon",
    instruction=STABLE_RULES
    + "\nYou are the Elephant Planner: hold full architecture context and split tasks cleanly with disjoint OWNS paths.",
)

android_data = LlmAgent(
    name="android_data",
    model="gemini-4-hydrogen",
    instruction=STABLE_RULES
    + "\nOWNS: app/src/main/java/com/bolaodosvei/app/{data,model,viewmodel,notifications}/**.",
)

android_ui = LlmAgent(
    name="android_ui",
    model="gemini-4-hydrogen",
    instruction=STABLE_RULES
    + "\nOWNS: app/src/main/java/com/bolaodosvei/app/{MainActivity.kt,ui/**} and app/src/main/res/**.",
)

sync_server = LlmAgent(
    name="sync_server",
    model="gemini-4-hydrogen",
    instruction=STABLE_RULES + "\nOWNS: server/**. Keep zero external npm dependencies.",
)

ios_builder = LlmAgent(
    name="ios_builder",
    model="gemini-4-hydrogen",
    instruction=STABLE_RULES + "\nOWNS: ios/** and .github/workflows/build-ios-ipa.yml.",
)

workers_fanout = ParallelAgent(
    name="workers_fanout_join",
    sub_agents=[android_data, android_ui, sync_server, ios_builder],
)

goldfish_verifier = LlmAgent(
    name="goldfish_verifier",
    model="gemini-4-neon",
    output_schema=GoldfishVerdict,
    instruction=(
        STABLE_RULES
        + "\nYou are the Goldfish Verifier (read-only, zero-bias fresh eyes). Audit every cited file:line, "
        + "verify commands passed, paste last 20 lines, and output PASS, REJECT, or ESCALATE (max 2 rounds)."
    ),
)

delivery_loop = LoopAgent(
    name="build_and_verify_loop",
    sub_agents=[workers_fanout, goldfish_verifier],
    max_iterations=2,
)

root_agent = SequentialAgent(
    name="bolaodosvei_adk_team",
    sub_agents=[elephant_planner, delivery_loop],
)
