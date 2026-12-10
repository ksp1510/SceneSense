# SceneSense AI Prompts

**Status:** Stub. Prompts, schemas and model configuration are specified in Phase 3.

To be documented here:

- System prompt for scene analysis (responsibilities in [TDD §7.5](TDD.md#75-prompt-design)).
- The structured-output JSON Schema for scene facts, with enums, and the validation applied to model output.
- Model configuration: `OPENAI_MODEL`, timeout, retries, image detail level. The model identifier is configuration, never a constant in code.
- Prompt versioning: every stored analysis records the prompt and schema version that produced it.

Constraint carried from [ADR-0005](adr/0005-exposure-not-inferred-from-phone-imagery.md): the vision model returns scene **content**, never exposure values or camera settings.
