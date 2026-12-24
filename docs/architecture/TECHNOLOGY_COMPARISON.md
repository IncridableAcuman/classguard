# ClassGuard — Technology Comparison

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| Status | **Decided on 2026-12-24:** Java 21 with Spring Boot for the server (D-03), Go for the agent (D-04). The text below is the comparison before the decision and was not changed. |
| Reviews | ADR-002 in `ARCHITECTURE_DECISION_RECORDS.md` |

## 1. Result

**The two options are practically equal. The experience of the developer decides.**

- Both can meet all requirements. The agent is written in Go in both cases.
- **Recommendation:** Go for the server **if** the developer can confidently write and review Go. Java with Spring Boot **if** the developer is clearly stronger in Java.
- ADR-002 recommended Go too firmly. It did not contain a weighted comparison, and the experience of the developer was marked as unknown.

**Why experience matters most here:** much code will be written with AI help. The developer is the only regular reviewer of security code. A developer can only find errors in a language they know well.

## 2. Options

| | A: Go | B: Java 21 and Spring Boot |
|---|---|---|
| Server | Modular program, Go standard library plus small libraries | Modular program, Spring Boot 4, Spring Security |
| Agent | Go | Go |
| Languages in the project | Go, TypeScript, SQL | Java, Go, TypeScript, SQL |
| Database, protocol, security rules | Same | Same |
| Module checks | Import rules | Module test tools |

## 3. Weighted comparison

Points from 1 (poor) to 5 (very good). Weights and points are judgments; nothing was measured.

| Criterion | Weight | A: Go | B: Java | Reason |
|---|---|---|---|---|
| Existing expertise of the developer | 20 | 3 | 4 | **Not confirmed.** The computer contains 5 build files that use Spring Boot, 3 Go modules, and 2 React projects. This shows contact with both, more often with Spring. It does not show skill or who wrote them. |
| Development time for one developer | 15 | 3 | 4 | Spring brings sessions, access rules, input checks, jobs, and data access. In Go these are separate small libraries or own code. Go saves time by sharing the protocol with the agent. |
| Security libraries and ecosystem | 15 | 3 | 4 | Spring Security documents passkeys, one-time tokens, device certificates, protection against forged requests, and factors with a time limit [1]. The last one fits FR-IAM-005. Its multi-factor page does not mention authenticator-app codes, so FR-IAM-002 may need own code in both options. Go has a strong TLS and cryptography library but no comparable access framework. |
| Agent-server protocol | 10 | 5 | 3 | With Go, both sides use the same definitions. With Java, they are generated from the OpenAPI file or written twice. The rules for old agent versions must be tested in both cases. |
| Testing | 5 | 4 | 4 | Both have good test tools and can use a real PostgreSQL. Go also allows the real agent code in the simulator with either server. |
| Deployment | 10 | 5 | 3 | Go: one file. Java: one file plus a Java runtime that also needs updates. Both run as a system service. |
| Long-term maintenance | 10 | 4 | 3 | Go releases are frequent, and each is supported until two newer ones exist [2]. Spring Boot has regular major versions with larger changes; the current one is 4.2 [3]. Java 21 is a long-term version; Eclipse Temurin names at least September 2031 [4]. |
| Developer tools and daily work | 5 | 4 | 4 | Go is small and builds quickly. Java has stronger editors and more examples for business software. |
| Memory and processor | 5 | 5 | 3 | Go programs normally need less memory and start faster. **Not measured here.** Both are expected to fit the assumed 4 GB server; load is only about 17 heartbeats per second. |
| Windows and Linux support | 5 | 4 | 4 | The server runs on Linux in both options. The agent is Go in both options, so Windows support is the same. |
| **Weighted result** | **100** | **3.75** | **3.65** | A difference below about 0.2 has no meaning |

## 4. What happens with other assumptions?

Only the points for existing expertise change.

| Situation | A: Go | B: Java | Better choice |
|---|---|---|---|
| Assumed above: some more Spring experience | 3.75 | 3.65 | No clear difference |
| Equal experience in both | 3.95 | 3.65 | Go |
| Clearly stronger in Java, little Go | 3.55 | 3.85 | Java |
| Clearly stronger in Go | 4.15 | 3.25 | Go |

Even in the second case, Go leads only because of the shared protocol and simple deployment.

## 5. Check of the main technical risk

The design needs the key of each device inside the TLS connection, with separate rules for console and agent on one port.

| Question | Go | Java |
|---|---|---|
| Self-made device certificate accepted without an authority | **Tested, works** | Expected through own trust rules in the server; **not tested** |
| No certificate request to browsers, required for agents, on one port | **Tested, works** | Expected through settings per host name; **not tested** |
| Revoked device refused on a resumed connection | **Tested, works** | Same rule: check on every request; **not tested** |
| Console connection used with the agent name | **Tested, refused with 421** | Needs own check; **not tested** |

The test used Go 1.26.0 with a temporary program outside the project. If Java is chosen, the same test must be the first technical step of Phase 04. A fallback would be a separate port for agents.

## 6. What changes if Java is chosen

| Document | Change |
|---|---|
| ADR-002, ADR-006, ADR-010 to ADR-014, ADR-024 | Other libraries; the decisions themselves stay |
| ADR-008, ADR-009 | Same design; needs the test in §5 |
| `BACKEND_ARCHITECTURE.md` §9 | Other directory layout |
| `DEPLOYMENT_ARCHITECTURE.md` §3 | Java runtime and its updates |
| Requirements, database, agent, threat model | No change |

## 7. Question to the Product Owner

Which statement fits the developer?

1. "I have built and maintained a server in Go." → Option A
2. "I am clearly more confident in Java and Spring." → Option B
3. "Equal." → Option A, because of the shared protocol

## Sources

Accessed 2026-12-24:
[1] Spring Security, multi-factor authentication: https://docs.spring.io/spring-security/reference/servlet/authentication/mfa.html and feature overview: https://docs.spring.io/spring-security/reference/features/index.html
[2] Go release policy: https://go.dev/doc/devel/release
[3] Spring Boot: https://spring.io/projects/spring-boot (supported with Java 17 to 27: https://docs.spring.io/spring-boot/system-requirements.html). End dates of free support were not available on the page.
[4] Eclipse Temurin support: https://adoptium.net/support (read through a search summary)
