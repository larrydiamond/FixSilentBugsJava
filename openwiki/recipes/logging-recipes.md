---
type: recipe-family
title: Logging recipes
description: CatchBlockErrorLogsMustIncludeException, a silent bug fix in FixSilentBugs, and RemovePrintStackTraceOfLoggedException, a cleanup in CodeCleanups; which logging APIs they recognise, where they stop, and how they relate to OpenRewrite's CompleteExceptionLogging and PrintStackTraceToLogError.
tags: [recipes, logging, slf4j, log4j, transtator, exceptions]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-22T00:02:10.492Z
sources:
  - id: openwiki-source-50431486230e3a31e1ebc434
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/CatchBlockErrorLogsMustIncludeException.java
  - id: openwiki-source-da419619a9937a9123e0c516
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RemovePrintStackTraceOfLoggedException.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-79dc077c7ac0837167fc2b37
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/LoggingTest.java
generated: { by: "claude-code", at: "2026-12-22T00:02:10.492Z" }
---

# Logging recipes

These recipes reimplement the transtator rules `ExceptionLogging` and `ExcessPrintStackTrace`. They belong to different
composites: losing the exception is a silent bug, so `CatchBlockErrorLogsMustIncludeException` runs in `FixSilentBugs`; a
duplicate stack trace is only noise, so `RemovePrintStackTraceOfLoggedException` runs in `CodeCleanups`.

## CatchBlockErrorLogsMustIncludeException

**Bug.** `log.error("Payment failed")` inside a catch block records that something failed, but drops the exception, so
the log has no stack trace and no cause.

**Fix.** Appends the caught exception as the last argument. SLF4J and Log4j 2 both treat a trailing `Throwable` as the
exception to log, after filling any `{}` placeholders, so `error("Payment {} failed", id)` becomes
`error("Payment {} failed", id, e)` and the message is unchanged. Every arity has a valid overload in both libraries:
`error(String)` becomes `error(String, Throwable)`, and longer calls fall through to the varargs form.

**Scope:**

- Only `error(..)` on `org.slf4j.Logger` and `org.apache.logging.log4j.Logger`, matched by type. The SLF4J 2 fluent API,
  Commons Logging and `java.util.logging` are not changed.
- The call must sit in a catch block directly. Walking up from the call, the recipe stops at the first catch clause. It
  gives up if it first reaches a lambda, a class body, an anonymous class or a method declaration, because code there may
  run after the catch block has finished. `finally` blocks are not catch blocks.
- Calls that already pass any `Throwable` argument are left alone, including a different exception that wraps the
  caught one.

**Relation to OpenRewrite.** OpenRewrite's `CompleteExceptionLogging` (rewrite-logging-frameworks) appends the exception only
when the message calls `getMessage()` or `getLocalizedMessage()`. This recipe also covers messages that mention no exception
at all. Both can run together: each skips a call that already ends with the exception.

## RemovePrintStackTraceOfLoggedException

**Problem.** After `logger.error("Import failed", e)`, a following `e.printStackTrace()` writes the same stack trace a second
time, to standard error, outside the logging configuration.

**Fix.** Within one block, the recipe collects the names of `Throwable` variables passed as the last argument to a logger
call. It then removes every `name.printStackTrace()` statement in that block for those names, whether it comes before or
after the log call. A call counts as a logger call when its method is declared by one of these types:

- `org.slf4j.Logger`
- `org.apache.logging.log4j.Logger`
- `org.apache.commons.logging.Log`
- `java.util.logging.Logger`
- `java.lang.System.Logger`

**Kept:**

- `printStackTrace()` when the same block logs no exception, or logs a different one.
- `printStackTrace(PrintStream)`.
- A log call in a nested block.

**Relation to OpenRewrite.** `PrintStackTraceToLogError` turns `printStackTrace()` into a logger call. Where the exception is
already logged, that would log it twice; this recipe removes the duplicate instead. Running this recipe first leaves only
unlogged `printStackTrace()` calls for `PrintStackTraceToLogError` to convert.

## Tests

`LoggingTest` puts `slf4j-api` and `log4j-api` on the parser classpath. Its tests cover:

- **SLF4J:** the transtator example, the `getMessage()` and placeholder cases, and a log call nested inside an `if`.
- **Log4j 2:** a multi-catch.
- **Error logs left alone:** a log outside the catch block, an existing `Throwable` argument, a wrapped cause, `warn`, a
  lambda, an anonymous class and `finally`.
- **`printStackTrace` removal:** with SLF4J, and with `java.util.logging` where the call comes before the log.
- **`printStackTrace` kept:** when the exception is not logged, or a different exception is.

## Related pages

- [Recipe tests and mutation testing](../testing/recipe-tests.md)
- [Architecture overview](../architecture/overview.md)
