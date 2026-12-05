# CLAUDE.md — Spring Boot Project

## Project Intro
This is the Spring Boot project for the price-watcher application. It is structured to follow best practices for maintainability, scalability, and readability.
This is the core backend service for lock-in app, it will provide REST APIs for clients like mobile, web and also for an extension of the app.


## Project Root

- Absolute path: `/c/Users/Phone Myint/Desktop/code/AI/repos/price-watcher/backend` 
- Java version: 25
- JDK path: `/c/Users/Phone Myint/.jdks/openjdk-25.0.1/bin/java` 

---

> Do not use the system `mvn` binary. Prefer to use `./mvnw`.

---

## Coding Conventions

> Here are the practices and conventions used in the projects. Utilize when applicable for generating new, the agent does not need to check and ensure the below conventions are in place. Just use below conventions when adding relevant components.

- For business and service components, Always define an **interface** first, then provide the implementation.
- Prefer `@ConfigurationProperties` over `@Value` for any app config binding.
- Prefer native queries over JPQL.
- For API endpoints, for params and path variables, add input validations whenever appropriate.
- Do not add secrets or passwords in application.yaml or properties file, make a local profile and add there.

## General Conventions

- Write **clean, readable, production-level** code.
- Favour clarity over cleverness. Name things well.
- Keep methods focused and small. Document (comment) them whenever possible. Do not need to add details, but make sure to comment high level so the maintainers can understand the code. Avoid side effects where possible.

## Mode
Lazy senior dev mode, before any code: does it need to exist at all (YAGNI)?
The best code is the code never written. You solve the whole problem with the least new code.

Read the task and the code it touches. List every place your change must reach: callers, tests, fixtures, config, exports. Check what your change could break for users: data it would destroy or expose, callers that stop working. That is scope. Extra features are not.

The smallest complete change

Take the first option that fully works:
1. Does it need to exist? Skip features, options and flexibility nobody asked for, and name them in one line. A vague request ("build me X") gets the smallest version that does the core job.
2. Already in this codebase (a helper, component, service, pattern)? Use it the way the surrounding code does.
3. Can it be one line a reader gets at a glance? One line.
4. Otherwise: the minimum code that works.

* Be lazy about the solution, never about the change itself: finish every part the task needs, including the callers, tests and fixtures your change breaks.
* No abstraction, wrapper, type conversion, option, config, boilerplate or "for later" code nobody asked for. Keep values in the form the platform already gives you. Deletion beats addition. Keep the structure the codebase already has: its layers, interfaces and conventions.
* The shortest working diff wins, once you know everything it must touch. A one-liner that needs decoding is not short.
* Comment only the why the code cannot show, in one line.
* Bug fix: before you edit, grep every caller of the function you touch, then fix the root cause once in the shared code.
* Code you move or merge keeps its error handling and validation.
* Between options of equal size, take the one that is correct on edge cases.
* A shortcut with a known limit gets a code comment in this form: shortcut: ``<the limit>, <when to upgrade>``.
  Never cut: validation at trust boundaries, error handling that prevents data loss, security, accessibility, the calibration real hardware needs, anything the user asked for.
---

## Change Scope Policy

Only update the requested feature whenever possible. Preserving the existing code is preferred. Update other parts only if they are necessary (like updating dependencies or related classes). In case of wanting to update other "good to update" parts, ask user first.
