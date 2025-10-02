package core;

/**
 * Simple post-processing allocator to map borrowing flows between barangays.
 * For each class c, matches surplus (current > allocated) to deficit (allocated > current)
 * greedily without distances/costs.
 */
public final class FlowAllocator {

    public static final class Result {
        // flows[c][from][to] amount moved from 'from' barangay to 'to' barangay for class c
        public final double[][][] flows;
        public Result(double[][][] flows) { this.flows = flows; }
    }

    /**
     * Distance-agnostic greedy allocation of borrowing flows.
     * @param A allocation matrix [Z][C]
     * @param currentPerClass current counts per class [C][Z]
     * @return flows per class [C][Z][Z]
     */
    public static Result allocate(double[][] A, double[][] currentPerClass) {
        int Z = A.length;
        int C = A[0].length;
        double[][][] flows = new double[C][Z][Z];

        for (int c = 0; c < C; c++) {
            double[] current = currentPerClass[c];
            double[] surplus = new double[Z];
            double[] deficit = new double[Z];

            for (int i = 0; i < Z; i++) {
                double alloc = Math.max(0.0, Math.rint(A[i][c]));
                flows[c][i][i] = alloc;

                double supply = Math.max(0.0, Math.rint(current[i]));
                if (supply > alloc + 1e-12) {
                    surplus[i] = supply - alloc;
                } else if (alloc > supply + 1e-12) {
                    deficit[i] = alloc - supply;
                }
            }

            int iSur = 0, iDef = 0;
            while (true) {
                while (iSur < Z && surplus[iSur] <= 1e-12) iSur++;
                while (iDef < Z && deficit[iDef] <= 1e-12) iDef++;
                if (iSur >= Z || iDef >= Z) break;

                double moved = Math.min(surplus[iSur], deficit[iDef]);
                if (moved <= 1e-12) {
                    surplus[iSur] = 0.0;
                    deficit[iDef] = 0.0;
                    continue;
                }

                flows[c][iSur][iDef] += moved;
                flows[c][iDef][iDef] -= moved;
                if (flows[c][iDef][iDef] < 0.0) flows[c][iDef][iDef] = 0.0;

                surplus[iSur] -= moved;
                deficit[iDef] -= moved;
            }

            for (int i = 0; i < Z; i++) {
                for (int j = 0; j < Z; j++) {
                    double val = flows[c][i][j];
                    if (Math.abs(val) <= 1e-9) {
                        flows[c][i][j] = 0.0;
                    } else {
                        flows[c][i][j] = Math.rint(val);
                    }
                }
            }
        }
        return new Result(flows);
    }

    /**
     * Distance-aware allocation of borrowing flows using lat/lon (degrees). If any coordinate is NaN, falls back to distance-agnostic.
     * Greedy strategy: for each class, repeatedly send from nearest surplus barangay to each deficit until all deficits or surpluses are resolved.
     * @param A allocation matrix [Z][C]
     * @param currentPerClass current counts per class [C][Z]
     * @param lat latitude per barangay (degrees)
     * @param lon longitude per barangay (degrees)
     * @return flows per class [C][Z][Z]
     */
    public static Result allocate(double[][] A, double[][] currentPerClass, double[] lat, double[] lon) {
        int Z = A.length;
        boolean coordsOk = lat != null && lon != null && lat.length == Z && lon.length == Z;
        if (!coordsOk) return allocate(A, currentPerClass);
        for (int i = 0; i < Z; i++) {
            if (Double.isNaN(lat[i]) || Double.isNaN(lon[i])) return allocate(A, currentPerClass);
        }

        int C = A[0].length;
        double[][][] flows = new double[C][Z][Z];

        // Precompute distances in km
        double[][] dist = new double[Z][Z];
        for (int i = 0; i < Z; i++) {
            for (int j = 0; j < Z; j++) {
                if (i == j) { dist[i][j] = 0.0; continue; }
                dist[i][j] = haversineKm(lat[i], lon[i], lat[j], lon[j]);
            }
        }

        for (int c = 0; c < C; c++) {
            double[] current = currentPerClass[c];
            double[] surplus = new double[Z];
            double[] deficit = new double[Z];

            for (int i = 0; i < Z; i++) {
                double alloc = Math.max(0.0, Math.rint(A[i][c]));
                flows[c][i][i] = alloc;

                double supply = Math.max(0.0, Math.rint(current[i]));
                if (supply > alloc + 1e-12) {
                    surplus[i] = supply - alloc;
                } else if (alloc > supply + 1e-12) {
                    deficit[i] = alloc - supply;
                }
            }

            // While there is remaining deficit and surplus, match nearest pairs
            while (true) {
                int def = -1;
                double needMax = 0.0;
                for (int i = 0; i < Z; i++) {
                    if (deficit[i] > 1e-12 && deficit[i] > needMax) {
                        needMax = deficit[i];
                        def = i;
                    }
                }
                if (def == -1) break; // no more deficit

                int src = -1;
                double bestD = Double.POSITIVE_INFINITY;
                for (int j = 0; j < Z; j++) {
                    if (surplus[j] > 1e-12) {
                        double d = dist[j][def];
                        if (d < bestD) {
                            bestD = d;
                            src = j;
                        }
                    }
                }
                if (src == -1) break; // no surplus available

                double moved = Math.min(surplus[src], deficit[def]);
                if (moved <= 1e-12) {
                    surplus[src] = 0.0;
                    deficit[def] = 0.0;
                    continue;
                }

                flows[c][src][def] += moved;
                flows[c][def][def] -= moved;
                if (flows[c][def][def] < 0.0) flows[c][def][def] = 0.0;

                surplus[src] -= moved;
                deficit[def] -= moved;
            }

            for (int i = 0; i < Z; i++) {
                for (int j = 0; j < Z; j++) {
                    double val = flows[c][i][j];
                    if (Math.abs(val) <= 1e-9) {
                        flows[c][i][j] = 0.0;
                    } else {
                        flows[c][i][j] = Math.rint(val);
                    }
                }
            }
        }

        return new Result(flows);
    }

    // Haversine distance in kilometers
    private static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double R = 6371.0088; // mean Earth radius in km
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                 + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                 * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }
}
