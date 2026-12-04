::: {align="center"}
# ShellGPT

### Your AI. Your Device. Your Local Compute.

**A chat-first AI assistant designed to execute real computing tasks
locally on Android through an internal Termux environment.**

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Execution](https://img.shields.io/badge/execution-local-2563EB?style=for-the-badge)
![Interface](https://img.shields.io/badge/interface-chat--first-8B5CF6?style=for-the-badge)
:::

------------------------------------------------------------------------

## The vision

ShellGPT brings the idea of AI-assisted code execution onto the user's
own Android device.

The concept is similar to ChatGPT executing Python in a server-side
computing environment. The key difference is **where the work happens**:

  -----------------------------------------------------------------------
  Server-based AI execution           ShellGPT
  ----------------------------------- -----------------------------------
  Code runs in a server environment   Commands and programs run locally
                                      on Android

  AI controls a remote execution      AI controls the device's internal
  environment                         Termux runtime

  Results return from the server      Results return from the user's
                                      device
  -----------------------------------------------------------------------

> **ShellGPT is not simply a terminal with an AI assistant. It is an AI
> assistant with a local computing environment.**

The user communicates through chat. The AI handles the technical work.

## How it works

``` mermaid
flowchart TD
    U([User]) -->|Natural-language request| AI[ChatGPT / AI Controller]
    AI -->|Tool calls and execution plan| EC[ShellGPT Execution Controller]
    EC -->|Local operations| T[Internal Termux Runtime]
    T -->|stdout · stderr · exit status · output| EC
    EC -->|Execution results| AI
    AI -->|Analyze, decide, continue| AI
    AI -->|Final response| U
```

### The execution cycle

1.  **Understand** --- ChatGPT interprets the user's request and
    determines the desired outcome.
2.  **Plan** --- the AI selects the tools and steps needed to complete
    the task.
3.  **Execute** --- the Execution Controller translates AI tool calls
    into local operations.
4.  **Observe** --- Termux runs the commands and returns actual
    execution results.
5.  **Evaluate** --- the AI analyzes the output, checks whether the task
    succeeded, and determines what to do next.
6.  **Continue** --- the AI can repeat the cycle until the task is
    complete or a real limitation must be reported.

The terminal is an execution layer behind the chat interface---not the
primary interface the user is expected to operate.

## Core architecture

  -----------------------------------------------------------------------
  Component                           Responsibility
  ----------------------------------- -----------------------------------
  **ChatGPT / AI Controller**         Understands requests, plans work,
                                      chooses tools, evaluates results,
                                      and decides next steps

  **ShellGPT Execution Controller**   Converts AI tool calls into
                                      operations that the local runtime
                                      can execute

  **Internal Termux Runtime**         Executes shell commands, scripts,
                                      programs, and local computing tasks

  **Result Feedback**                 Returns process output and status
                                      to the AI for analysis and
                                      follow-up
  -----------------------------------------------------------------------

## Local computing capabilities

The intended environment is designed to support local computing
capabilities available through Termux, subject to device architecture,
installed packages, Android permissions, and runtime configuration.

  -----------------------------------------------------------------------
  Area                                Intended capabilities
  ----------------------------------- -----------------------------------
  Shell                               Bash and compatible command-line
                                      tools

  Python                              Python runtime and package
                                      ecosystem through `pip`

  Package management                  `pkg`, `apt`, and `dpkg`

  Development                         Git, compilers, and available
                                      toolchains

  Linux utilities                     Compatible command-line utilities
                                      and programs

  Local files                         File and directory operations
                                      within available access

  Automation                          Multi-step tasks that can be
                                      performed in the local environment
  -----------------------------------------------------------------------

**Capability status matters:** a binary being present in a bootstrap
does not prove that every function is installed, executable, or
validated on a physical device. Availability, installation, execution,
and device-level validation are distinct states.

## AI authority and user intent

ShellGPT's intended direction is to let the AI perform real actions on
the local device---not merely explain how the user could perform them
manually.

The user's explicitly stated design intent is:

-   Sensitive actions explicitly requested by the user are intended to
    be carried out.
-   Risky actions explicitly requested by the user are intended to be
    carried out.
-   The AI is intended to have direct, automatic access to the device
    through ShellGPT's local execution capabilities.
-   The user's instructions are intended to be acted upon, rather than
    being reduced to suggestions or terminal commands for the user to
    type.
-   The user has stated that this intent is conscious and that they
    understand the possible consequences.

This is a core product-intent statement: ShellGPT is not meant to reject
a requested task solely because it is categorized as sensitive or risky.

### Intent, capability, and actual execution

The implementation must distinguish three things:

  -----------------------------------------------------------------------
  Dimension                           Meaning
  ----------------------------------- -----------------------------------
  **User authorization and intent**   What the user has consciously
                                      requested and authorized

  **Technical capability**            What the application and runtime
                                      can actually perform on the device

  **External constraints**            Android permissions, application
                                      sandbox, file access, root status,
                                      package availability, and
                                      applicable safety or legal
                                      requirements
  -----------------------------------------------------------------------

A user's stated intent does not automatically grant Android root
privileges, bypass the application sandbox, or remove operating-system
restrictions. The AI must report actual outcomes truthfully: it must not
claim that an action succeeded if it failed or could not be performed
with the available access.

## Design principles

-   **Chat-first experience:** the user communicates with the AI; the
    terminal is not the main user interface.
-   **Local execution:** commands and programs run on the Android
    device, not in the AI server environment.
-   **AI-directed workflow:** the AI plans, executes, inspects results,
    corrects errors, and continues.
-   **Real feedback loop:** actual output and process status return to
    the AI and inform its next action.
-   **Practical local computing:** the runtime aims to expose the
    computing capabilities supported by the device and installed
    environment.
-   **Honest execution reporting:** feature presence must not be
    confused with successful testing; limitations and failures must be
    reported accurately.

## The end goal

ShellGPT aims to make local computing feel like working with an AI
assistant:

You describe what needs to be done. The AI determines how to do it,
operates the local computing environment, inspects the results, and
continues working toward the requested outcome.

::: {align="center"}
### The user talks to the AI. The AI works on the device.

**Not a terminal that happens to have AI.\
An AI that can use a local computing environment.**
:::
