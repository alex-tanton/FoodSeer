# M0 eval: surplus rescue matching

Claim: at least 20% more surplus sold than the best equal-budget baseline, at most 3.0 alerts per sale, 0 unsafe alerts in every run, Cliff's delta >= 0.33.

Seeds: [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20] (scored seeds). 400 customers, 14 days, 5 listings per day per seed.

Result: **PASS**

| Check | Value | Target | Met |
| :- | -: | -: | :-: |
| Sell-through vs Most recent K (hard filters) | +104.7% | >= +20% | yes |
| Alerts per sale (median) | 2.47 | <= 3.0 | yes |
| Unsafe alerts (all seeds) | 0 | 0 | yes |
| Cliff's delta vs Most recent K (hard filters) | 1.000 (large) | >= 0.33 | yes |

Medians over seeds:

| Approach | Sell-through | Alerts per sale | Unsafe alerts (total) | Cliff's delta vs matcher |
| :- | -: | -: | -: | -: |
| Rescue matching (this feature) | 0.809 | 2.47 | 0 | – |
| Notify everyone | 0.977 | 68.13 | 63770 | -1.000 |
| Random K (hard filters) | 0.376 | 5.32 | 0 | 1.000 |
| Most recent K (hard filters) | 0.395 | 5.06 | 0 | 1.000 |

Per seed (sell-through, alerts per sale):

| Seed | Rescue matching (this feature) | Notify everyone | Random K (hard filters) | Most recent K (hard filters) |
| -: | -: | -: | -: | -: |
| 1 | 0.801, 2.50 | 0.965, 72.16 | 0.383, 5.22 | 0.400, 4.99 |
| 2 | 0.855, 2.34 | 0.983, 69.83 | 0.436, 4.58 | 0.404, 4.95 |
| 3 | 0.765, 2.61 | 0.971, 63.78 | 0.325, 6.15 | 0.378, 5.29 |
| 4 | 0.779, 2.57 | 0.986, 64.81 | 0.379, 5.28 | 0.413, 4.84 |
| 5 | 0.832, 2.40 | 1.000, 68.29 | 0.371, 5.39 | 0.420, 4.77 |
| 6 | 0.804, 2.49 | 0.992, 74.67 | 0.410, 4.88 | 0.434, 4.61 |
| 7 | 0.834, 2.40 | 0.979, 67.96 | 0.347, 5.77 | 0.392, 5.10 |
| 8 | 0.825, 2.43 | 0.980, 71.61 | 0.398, 5.02 | 0.411, 4.87 |
| 9 | 0.814, 2.46 | 0.990, 74.27 | 0.373, 5.37 | 0.346, 5.77 |
| 10 | 0.803, 2.49 | 0.963, 63.06 | 0.354, 5.66 | 0.406, 4.93 |
| 11 | 0.749, 2.67 | 0.953, 63.06 | 0.341, 5.86 | 0.367, 5.45 |
| 12 | 0.747, 2.68 | 0.944, 65.88 | 0.311, 6.43 | 0.362, 5.52 |
| 13 | 0.830, 2.41 | 0.989, 62.36 | 0.407, 4.91 | 0.405, 4.93 |
| 14 | 0.823, 2.43 | 0.956, 67.47 | 0.399, 5.02 | 0.327, 6.11 |
| 15 | 0.790, 2.53 | 1.000, 67.63 | 0.372, 5.38 | 0.411, 4.87 |
| 16 | 0.803, 2.49 | 0.976, 75.47 | 0.403, 4.97 | 0.395, 5.07 |
| 17 | 0.747, 2.68 | 0.957, 69.14 | 0.409, 4.89 | 0.381, 5.25 |
| 18 | 0.840, 2.38 | 0.946, 72.73 | 0.302, 6.62 | 0.322, 6.21 |
| 19 | 0.820, 2.44 | 0.977, 65.42 | 0.379, 5.28 | 0.342, 5.84 |
| 20 | 0.840, 2.38 | 0.973, 77.99 | 0.360, 5.55 | 0.396, 5.05 |

Reproduce with: mvn -Dtest=M0RescueEval -Dsurefire.failIfNoSpecifiedTests=false test
