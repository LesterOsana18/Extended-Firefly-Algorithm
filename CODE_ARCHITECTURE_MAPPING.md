# 🧭 Code–Architecture Mapping: Extended Firefly Algorithm (EFA)

This document maps each process in the **Proposed System Architecture** to its exact implementation in the `ExtendedFireflyAlgorithm.java` code.  
It serves as a guide to show how the theoretical model corresponds to the actual system logic.

---
## 📘 Code–Architecture Mapping Table

| **Architecture Stage / Component** | **Description** | **Implementation in Code** | **Relevant Methods / Sections** |
|------------------------------------|--------------------------------------|-----------------------------|----------------------------------|
| **1. Initialization of Firefly** | Randomly initialize population of fireflies within lower and upper bounds. | Creates and evaluates initial solutions before optimization begins. | `initializePopulation()` |
| **2. Objective Function Evaluation** | Evaluate each firefly’s solution based on fitness while checking constraints. | Applies objective function and stores corresponding fitness values. | `function.evaluate()`, `updateBest()` |
| **Modification #1: Objective Function Filtering** | Apply domain-specific constraints and discard infeasible solutions before evaluation. | Checks solution feasibility before computing fitness. Infeasible ones are set to infinity to exclude them from selection. | Implemented inside `optimize()`:<br>`DomainConstraintEvaluator.isFeasible()` |
| **3. Ranking of Firefly** | Rank fireflies based on their brightness or fitness. | Conducts implicit ranking through pairwise comparisons (`if brightness[i] > brightness[j]`). | Implemented in the double loop within `optimize()` |
| **4. Find the Current Best Function** | Identify the best-performing firefly each iteration. | Updates global best value and solution vector whenever a better one is found. | `updateBest()` |
| **5. Firefly Movement Toward Better Solution** | Move less bright fireflies toward brighter ones; perform random walks otherwise. | Moves fireflies based on attractiveness β or performs random exploration. | `moveFirefly()` and `randomWalk()` |
| **Modification #2: Apply Hamming Distance (Diversity Control)** | Maintain diversity by computing pairwise Hamming distances and reinitializing overly similar fireflies. | Uses encoded representation to compute Hamming distance and applies threshold-based reinitialization. | `applyDiversityControl()`, `calculateHammingDistance()`, `reinitializeFirefly()` |
| **Modification #3: Dynamic Self-Adaptive Adjustments** | Dynamically adjust parameters (inertia weight and step-size) during iterations to balance exploration and exploitation. | Updates self-adaptive inertia (`w_t`) and dynamic step-size (`c`) each generation. | `computeSelfAdaptiveInertiaWeight()`, `computeDynamicStepFactor()` |
| **6. Iteration = Max Generation?** | Check termination condition based on max generation count. | Controlled by the main optimization loop. | `for (int gen = 0; gen < generations; gen++)` inside `optimize()` |
| **7. Display Optimal Emergency Response Allocation** | Output final optimized allocation results. | Prints or retrieves best-found solution after all iterations. | `printResult()`, `getBestSolution()` |

---
## 🧩 Summary

The **Extended Firefly Algorithm (EFA)** implementation faithfully mirrors the system architecture.  
Each modification corresponds to a clearly defined code segment:

- **Modification #1 – Objective Function Filtering** → Ensures all candidate solutions meet domain constraints before evaluation.  
- **Modification #2 – Hamming Distance (Diversity Control)** → Prevents population stagnation by reinitializing overly similar fireflies.  
- **Modification #3 – Dynamic Self-Adaptive Adjustments** → Adapts search behavior dynamically to balance exploration and exploitation.  

This structure ensures that the code not only adheres to the theoretical model but also remains flexible, readable, and traceable for future maintenance and validation.

---
### 📂 File Reference
- **Source file:** `src/core/ExtendedFireflyAlgorithm.java`
- **Related classes:**  
  - `ObjectiveFunction.java`  
  - `DomainConstraintEvaluator.java`  
  - `DataLoader.java`

---

**Authors:** Rendel Abainza, Wendel de Dios, Lester Osana, John Paul Viado  
**Institution:** Polytechnic University of the Philippines (2025)
