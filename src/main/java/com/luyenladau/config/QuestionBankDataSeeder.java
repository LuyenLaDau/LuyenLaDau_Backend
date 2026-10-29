package com.luyenladau.config;

import com.luyenladau.domain.questionbank.entity.QuestionBank;
import com.luyenladau.domain.questionbank.repository.QuestionBankRepository;
import com.luyenladau.domain.questionbank.entity.QuestionBankSeedState;
import com.luyenladau.domain.questionbank.repository.QuestionBankSeedStateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Initializes sample questions once and preserves later admin edits/deletions.
 */
@Slf4j
@Component
@Order(3)
@RequiredArgsConstructor
public class QuestionBankDataSeeder implements CommandLineRunner {

    private final QuestionBankRepository questionBankRepository;
    private final QuestionBankSeedStateRepository seedStateRepository;
    private static final String SEED_ID = "default-question-bank";

    @Override
    @Transactional
    public void run(String... args) {
        if (seedStateRepository.existsById(SEED_ID)) return;
        if (questionBankRepository.count() > 0) {
            seedStateRepository.save(new QuestionBankSeedState(SEED_ID));
            log.info("Question bank already seeded — skipping.");
            return;
        }

        log.info("Seeding question bank with sample data...");

        List<QuestionBank> questions = List.of(
                QuestionBank.builder()
                        .category("DevOps, Cloud & Security")
                        .domain("General Tech")
                        .level("Junior")
                        .question("What are some common security vulnerabilities in web applications, and how can you prevent them?")
                        .answer("Common security vulnerabilities in web applications include SQL injection, cross-site scripting (XSS), cross-site request forgery (CSRF), file inclusion vulnerabilities, and insecure direct object references, which can be prevented through secure coding practices, input validation, sanitization, and the use of frameworks and libraries that enforce security best practices.")
                        .targetRoles(List.of("Database Administrator", "Backend Engineer", "Data Engineer", "Software Engineer", "Security Engineer"))
                        .skills(List.of("SQL & Relational Databases", "Cybersecurity"))
                        .build(),

                QuestionBank.builder()
                        .category("Backend & System Design")
                        .domain("General Tech")
                        .level("Mid")
                        .question("Explain the CAP theorem and its implications for distributed systems design.")
                        .answer("The CAP theorem states that a distributed system can only guarantee two of three properties simultaneously: Consistency (all nodes see the same data), Availability (every request receives a response), and Partition Tolerance (the system continues to operate despite network failures). In practice, since network partitions are unavoidable, systems must choose between CP (strong consistency, may be unavailable during partitions) or AP (always available, may return stale data).")
                        .targetRoles(List.of("Backend Engineer", "Software Engineer", "System Architect"))
                        .skills(List.of("System Design", "Distributed Systems"))
                        .build(),

                QuestionBank.builder()
                        .category("Frontend & Mobile")
                        .domain("General Tech")
                        .level("Junior")
                        .question("What is the Virtual DOM in React, and why is it used?")
                        .answer("The Virtual DOM is a lightweight in-memory representation of the real DOM. React uses it to improve performance by batching DOM updates. When state changes, React creates a new Virtual DOM tree, diffs it against the previous one (reconciliation), and applies only the minimal set of changes to the real DOM, avoiding expensive full-page re-renders.")
                        .targetRoles(List.of("Frontend Engineer", "Software Engineer", "Full Stack Developer"))
                        .skills(List.of("React", "JavaScript", "Web Development"))
                        .build(),

                QuestionBank.builder()
                        .category("Data & AI/ML")
                        .domain("General Tech")
                        .level("Mid")
                        .question("Explain the difference between supervised, unsupervised, and reinforcement learning.")
                        .answer("Supervised learning uses labeled data to train models for prediction (classification/regression). Unsupervised learning finds hidden patterns in unlabeled data (clustering, dimensionality reduction). Reinforcement learning trains agents to make sequential decisions by maximizing cumulative rewards through trial and error in an environment.")
                        .targetRoles(List.of("Data Scientist", "ML Engineer", "Data Engineer"))
                        .skills(List.of("Machine Learning", "Data Science"))
                        .build(),

                QuestionBank.builder()
                        .category("Backend & System Design")
                        .domain("General Tech")
                        .level("Senior")
                        .question("Design a URL shortener service like bit.ly that handles 100M URLs per month.")
                        .answer("Key components: (1) API layer for create/redirect, (2) Base62 encoding of auto-increment IDs or MD5 hash for short codes, (3) NoSQL store (DynamoDB/Cassandra) for key-value lookups, (4) Cache layer (Redis) for hot URLs, (5) 301 redirects for SEO, (6) Rate limiting, (7) Analytics pipeline. For scale: horizontal scaling with consistent hashing, CDN for popular URLs, async analytics via Kafka.")
                        .targetRoles(List.of("Backend Engineer", "System Architect", "Software Engineer"))
                        .skills(List.of("System Design", "Distributed Systems", "Database Design"))
                        .build(),

                QuestionBank.builder()
                        .category("Behavioral")
                        .domain("General Tech")
                        .level("Junior")
                        .question("Tell me about a time you had to deal with a tight deadline. How did you handle it?")
                        .answer("Use the STAR method: describe the Situation (project context, why the deadline was tight), Task (your specific responsibility), Action (how you prioritized, communicated with stakeholders, cut scope or worked overtime, delegated tasks), and Result (delivered on time, lessons learned, what you'd do differently).")
                        .targetRoles(List.of("Software Engineer", "Project Manager", "Product Manager"))
                        .skills(List.of("Communication", "Time Management"))
                        .build(),

                QuestionBank.builder()
                        .category("DevOps, Cloud & Security")
                        .domain("General Tech")
                        .level("Mid")
                        .question("What is the difference between Docker and Kubernetes? When would you use each?")
                        .answer("Docker is a containerization platform that packages applications with their dependencies into portable containers. Kubernetes is a container orchestration platform that manages the deployment, scaling, and networking of multiple containers across a cluster. Use Docker for building and running individual containers; use Kubernetes when you need to orchestrate multiple containers at scale with features like auto-scaling, load balancing, rolling updates, and self-healing.")
                        .targetRoles(List.of("DevOps Engineer", "Backend Engineer", "SRE", "Cloud Engineer"))
                        .skills(List.of("Docker", "Kubernetes", "Cloud Infrastructure"))
                        .build(),

                QuestionBank.builder()
                        .category("Backend & System Design")
                        .domain("General Tech")
                        .level("Junior")
                        .question("What is the difference between SQL and NoSQL databases? When should you use each?")
                        .answer("SQL databases are relational, use structured schemas and SQL for queries (PostgreSQL, MySQL). They excel at complex queries, ACID transactions, and structured data. NoSQL databases (MongoDB, Redis, Cassandra) offer flexible schemas, horizontal scaling, and are optimized for specific data models (document, key-value, column-family, graph). Use SQL for structured data with complex relationships; NoSQL for high-volume, schema-flexible, or distributed workloads.")
                        .targetRoles(List.of("Backend Engineer", "Database Administrator", "Data Engineer"))
                        .skills(List.of("SQL & Relational Databases", "NoSQL", "Database Design"))
                        .build(),

                QuestionBank.builder()
                        .category("Frontend & Mobile")
                        .domain("General Tech")
                        .level("Mid")
                        .question("Explain the concept of state management in React. Compare useState, useReducer, Context API, and Redux.")
                        .answer("useState is for simple local state. useReducer handles complex state logic with actions/reducers (similar to Redux pattern but local). Context API provides a way to pass data through the component tree without prop drilling, suitable for theme/auth/locale. Redux is an external state management library for large-scale apps with predictable state via a single store, actions, reducers, and middleware. Choose based on complexity: useState → useReducer → Context → Redux/Zustand.")
                        .targetRoles(List.of("Frontend Engineer", "Full Stack Developer"))
                        .skills(List.of("React", "State Management", "JavaScript"))
                        .build(),

                QuestionBank.builder()
                        .category("DevOps, Cloud & Security")
                        .domain("General Tech")
                        .level("Senior")
                        .question("Design a CI/CD pipeline for a microservices architecture. What tools and stages would you include?")
                        .answer("Stages: (1) Source — Git push triggers pipeline (GitHub Actions/GitLab CI/Jenkins), (2) Build — compile, lint, unit tests per service, Docker image build, (3) Test — integration tests, contract tests (Pact), security scanning (Snyk/Trivy), (4) Artifact — push images to registry (ECR/GCR), (5) Deploy — Staging via Helm/ArgoCD to K8s, canary/blue-green deployments, (6) Verify — smoke tests, monitoring checks, (7) Promote — production deployment with rollback capability. Key practices: trunk-based development, feature flags, infrastructure as code (Terraform).")
                        .targetRoles(List.of("DevOps Engineer", "SRE", "Platform Engineer"))
                        .skills(List.of("CI/CD", "Docker", "Kubernetes", "Cloud Infrastructure"))
                        .build(),

                QuestionBank.builder()
                        .category("Data & AI/ML")
                        .domain("General Tech")
                        .level("Junior")
                        .question("What is the difference between INNER JOIN and LEFT JOIN in SQL? Provide examples.")
                        .answer("INNER JOIN returns only rows that have matching values in both tables. LEFT JOIN returns all rows from the left table and matched rows from the right table; unmatched right-side columns are NULL. Example: SELECT * FROM orders INNER JOIN customers ON orders.customer_id = customers.id — returns only orders with valid customers. LEFT JOIN would include orders even if the customer was deleted.")
                        .targetRoles(List.of("Data Analyst", "Backend Engineer", "Data Engineer", "Database Administrator"))
                        .skills(List.of("SQL & Relational Databases"))
                        .build(),

                QuestionBank.builder()
                        .category("Behavioral")
                        .domain("General Tech")
                        .level("Mid")
                        .question("Describe a situation where you had to resolve a conflict within your team.")
                        .answer("Use STAR: Situation (team disagreement about architecture/approach), Task (your role in resolving it), Action (actively listened to all perspectives, organized a meeting to discuss trade-offs, proposed a compromise or data-driven evaluation, facilitated consensus), Result (team aligned on a solution, improved communication process, stronger working relationship). Emphasize empathy, active listening, and focusing on shared goals.")
                        .targetRoles(List.of("Software Engineer", "Team Lead", "Engineering Manager"))
                        .skills(List.of("Communication", "Leadership", "Conflict Resolution"))
                        .build()
        );

        questionBankRepository.saveAll(questions);
        seedStateRepository.save(new QuestionBankSeedState(SEED_ID));
        log.info("Seeded {} question bank entries.", questions.size());
    }
}
