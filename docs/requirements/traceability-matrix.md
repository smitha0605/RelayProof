# Requirements Traceability Matrix

| Requirement | Implementing module | Verification |
|---|---|---|
| FR-01–06 Authentication/users | Identity | Auth integration tests; user admin API tests |
| FR-07–12 Incident management | Incident | Incident service/API integration tests |
| FR-13–17 Investigation | Investigation | Validation and persistence tests |
| FR-18–22 Evidence | Evidence | Upload/download security tests |
| FR-23–26 Scoring | Handoff/Scoring | Unit tests for every criterion and boundary |
| FR-27–35 Handoff | Handoff | State transition, permission and concurrency tests |
| FR-36 Timeline | Activity | Ordering and event creation tests |
| FR-37–39 Audit | Audit | Event persistence and access-control tests |
| FR-40–41 Dashboard | Dashboard | API and frontend tests |
| NFR-01–06 Security/reliability | Cross-cutting | Security tests; transactional integration tests |
| NFR-07 Performance | Cross-cutting | Basic measured smoke/load test |
| NFR-08 Maintainability | Architecture | Package/module review |
| NFR-09 Testability | All modules | CI test suite |
| NFR-10 Usability | Frontend | Component tests and manual keyboard review |
| NFR-11 Portability | Build/deployment | Fresh-machine setup verification |
| NFR-12 Observability | Cross-cutting | Log inspection; secret-leak checks |

## Release gate
A requirement is complete only when its implementation exists, its verification passes, and the relevant documentation is updated. A checkbox or generated code alone is not proof.
