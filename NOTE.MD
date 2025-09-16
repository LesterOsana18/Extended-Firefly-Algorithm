![note to myself](src/core/ExtendedFireflyAlgorithm.java)
ctrl + g (:113)

To maintain population diversity within the Extended Firefly Algorithm
and mitigate the risk of premature convergence, a specific diversity threshold,
T_h, is employed. This threshold is dynamically calculated as 5% of the total
solution string length (L), represented by the formula:

T_h = c * L

make the threshold dynamic
