package com.makethefuture.customautofit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mirrored left/right weapon placement, the way a human player lays out a ship:
 * identical weapons go on matching port/starboard mounts and the odd one out goes on the centerline.
 *
 * <p>Coordinate convention (verified against the vanilla .ship files and WeaponSlotAPI.getLocation() usage):
 * a slot location is {@code x = forward (nose = +x), y = lateral (+y = port/left, -y = starboard/right)}, so
 * {@code y == 0} is the centerline, and a mirrored slot has {@code y' = -y} and {@code angle' = -angle}.
 *
 * <p>This class is pure Java and only ever <em>moves</em> already-chosen weapons between interchangeable slots,
 * so total OP, weapon counts and credit cost are unchanged.
 */
public final class WeaponSymmetryPlanner {

    public static final float CENTER_TOLERANCE = 2.5f;
    public static final float FORWARD_TOLERANCE = 4.0f;
    public static final float LATERAL_TOLERANCE = 4.0f;
    public static final float ANGLE_TOLERANCE = 10.0f;
    public static final float ARC_TOLERANCE = 10.0f;

    private WeaponSymmetryPlanner() {}

    /** Slots of one interchangeable bucket, split into mirrored pairs, centerline slots and unpaired leftovers. */
    public static final class SlotGroup {
        public final List<WeaponPlanner.SlotSpec[]> pairs = new ArrayList<WeaponPlanner.SlotSpec[]>();
        public final List<WeaponPlanner.SlotSpec> centers = new ArrayList<WeaponPlanner.SlotSpec>();
        public final List<WeaponPlanner.SlotSpec> unpaired = new ArrayList<WeaponPlanner.SlotSpec>();
        public final List<WeaponPlanner.SlotSpec> all = new ArrayList<WeaponPlanner.SlotSpec>();
    }

    public static boolean hasGeometry(WeaponPlanner.SlotSpec s) {
        return s != null && !Float.isNaN(s.locationX) && !Float.isNaN(s.locationY);
    }

    public static boolean isCenterline(WeaponPlanner.SlotSpec s) {
        return hasGeometry(s) && Math.abs(s.locationY) <= CENTER_TOLERANCE;
    }

    static float normalizeAngle(float a) {
        a = a % 360f;
        if (a > 180f) a -= 360f;
        if (a <= -180f) a += 360f;
        return a;
    }

    /** True when b is the port/starboard mirror image of a. */
    public static boolean isMirror(WeaponPlanner.SlotSpec a, WeaponPlanner.SlotSpec b) {
        if (!hasGeometry(a) || !hasGeometry(b) || a == b) return false;
        if (Math.abs(a.locationY) <= CENTER_TOLERANCE || Math.abs(b.locationY) <= CENTER_TOLERANCE) return false;
        if (Math.abs(a.locationY + b.locationY) > LATERAL_TOLERANCE) return false;
        if (Math.abs(a.locationX - b.locationX) > FORWARD_TOLERANCE) return false;
        if (!bucketKey(a).equals(bucketKey(b))) return false;
        if (Math.abs(normalizeAngle(a.angle + b.angle)) > ANGLE_TOLERANCE) return false;
        if (!Float.isNaN(a.arc) && !Float.isNaN(b.arc) && Math.abs(a.arc - b.arc) > ARC_TOLERANCE) return false;
        return true;
    }

    /** Slots are interchangeable only within the same type, size, role, mount style and front/rear facing. */
    static String bucketKey(WeaponPlanner.SlotSpec s) {
        boolean rear = Math.abs(normalizeAngle(s.angle)) > 100f;
        return s.slotType + "|" + s.size + "|" + s.role + "|" + (s.hardpoint ? "H" : "T") + "|" + (rear ? "R" : "F");
    }

    private static final Comparator<WeaponPlanner.SlotSpec> SLOT_ORDER = new Comparator<WeaponPlanner.SlotSpec>() {
        @Override
        public int compare(WeaponPlanner.SlotSpec a, WeaponPlanner.SlotSpec b) {
            int c = Integer.compare(Math.round(Math.abs(normalizeAngle(a.angle)) / 15f),
                    Math.round(Math.abs(normalizeAngle(b.angle)) / 15f));
            if (c != 0) return c;
            c = Float.compare(b.locationX, a.locationX); // forward-most first
            if (c != 0) return c;
            return a.slotId.compareTo(b.slotId);
        }
    };

    /** Splits slots (that have geometry) into buckets and, per bucket, into mirrored pairs / centerline / unpaired. */
    public static Map<String, SlotGroup> groupSlots(List<WeaponPlanner.SlotSpec> slots, Set<String> lockedSlotIds) {
        Map<String, List<WeaponPlanner.SlotSpec>> buckets = new LinkedHashMap<String, List<WeaponPlanner.SlotSpec>>();
        if (slots != null) {
            for (WeaponPlanner.SlotSpec s : slots) {
                if (!hasGeometry(s)) continue;
                if (lockedSlotIds != null && lockedSlotIds.contains(s.slotId)) continue;
                String key = bucketKey(s);
                List<WeaponPlanner.SlotSpec> l = buckets.get(key);
                if (l == null) {
                    l = new ArrayList<WeaponPlanner.SlotSpec>();
                    buckets.put(key, l);
                }
                l.add(s);
            }
        }
        Map<String, SlotGroup> out = new LinkedHashMap<String, SlotGroup>();
        for (Map.Entry<String, List<WeaponPlanner.SlotSpec>> e : buckets.entrySet()) {
            List<WeaponPlanner.SlotSpec> list = e.getValue();
            Collections.sort(list, SLOT_ORDER);
            SlotGroup g = new SlotGroup();
            g.all.addAll(list);
            Set<WeaponPlanner.SlotSpec> used = new HashSet<WeaponPlanner.SlotSpec>();
            for (WeaponPlanner.SlotSpec a : list) {
                if (isCenterline(a)) {
                    g.centers.add(a);
                    used.add(a);
                }
            }
            for (WeaponPlanner.SlotSpec a : list) {
                if (used.contains(a)) continue;
                WeaponPlanner.SlotSpec best = null;
                float bestDelta = Float.MAX_VALUE;
                for (WeaponPlanner.SlotSpec b : list) {
                    if (b == a || used.contains(b) || !isMirror(a, b)) continue;
                    float delta = Math.abs(a.locationY + b.locationY) + Math.abs(a.locationX - b.locationX);
                    if (delta < bestDelta) {
                        bestDelta = delta;
                        best = b;
                    }
                }
                if (best != null) {
                    used.add(a);
                    used.add(best);
                    g.pairs.add(a.locationY >= best.locationY
                            ? new WeaponPlanner.SlotSpec[] { a, best }
                            : new WeaponPlanner.SlotSpec[] { best, a });
                }
            }
            for (WeaponPlanner.SlotSpec a : list) {
                if (!used.contains(a)) g.unpaired.add(a);
            }
            out.put(e.getKey(), g);
        }
        return out;
    }

    /** slotId -> slotId of its mirror image, for slots that have one (both directions). */
    public static Map<String, String> mirrorPartners(List<WeaponPlanner.SlotSpec> slots) {
        Map<String, String> partners = new HashMap<String, String>();
        for (SlotGroup g : groupSlots(slots, null).values()) {
            for (WeaponPlanner.SlotSpec[] p : g.pairs) {
                partners.put(p[0].slotId, p[1].slotId);
                partners.put(p[1].slotId, p[0].slotId);
            }
        }
        return partners;
    }

    /**
     * Rearranges the chosen weapons inside each interchangeable slot bucket so identical weapons sit on mirrored
     * port/starboard slots and odd singletons sit on the centerline. Slots without geometry, locked slots and
     * slots that are not in {@code slots} (built-in/hidden/kept) are never touched. Insertion order of the
     * assignment map is preserved for slots that keep their weapon; moved weapons are re-keyed in slot order.
     */
    public static Map<String, WeaponPlanner.WeaponCandidate> redistribute(
            List<WeaponPlanner.SlotSpec> slots,
            Map<String, WeaponPlanner.WeaponCandidate> assignments,
            Set<String> lockedSlotIds) {
        if (slots == null || assignments == null || assignments.isEmpty()) return assignments;
        Map<String, WeaponPlanner.WeaponCandidate> result = new LinkedHashMap<String, WeaponPlanner.WeaponCandidate>(assignments);

        // first-occurrence rank of every weapon id == the planner's own priority order
        final Map<String, Integer> rank = new HashMap<String, Integer>();
        int i = 0;
        for (WeaponPlanner.WeaponCandidate c : assignments.values()) {
            if (!rank.containsKey(c.weaponId)) rank.put(c.weaponId, i);
            i++;
        }

        for (SlotGroup g : groupSlots(slots, lockedSlotIds).values()) {
            Map<String, WeaponPlanner.WeaponCandidate> arranged = arrange(g, assignments, rank);
            if (arranged == null) continue;
            for (WeaponPlanner.SlotSpec s : g.all) result.remove(s.slotId);
            result.putAll(arranged);
        }

        // keep deterministic slot order matching the original slot list
        Map<String, WeaponPlanner.WeaponCandidate> ordered = new LinkedHashMap<String, WeaponPlanner.WeaponCandidate>();
        for (String id : assignments.keySet()) {
            if (result.containsKey(id)) ordered.put(id, result.get(id));
        }
        for (Map.Entry<String, WeaponPlanner.WeaponCandidate> e : result.entrySet()) {
            if (!ordered.containsKey(e.getKey())) ordered.put(e.getKey(), e.getValue());
        }
        return ordered;
    }

    /** Returns the new slotId->weapon mapping for this bucket, or null when nothing changes / is not valid. */
    private static Map<String, WeaponPlanner.WeaponCandidate> arrange(
            SlotGroup g, Map<String, WeaponPlanner.WeaponCandidate> assignments, final Map<String, Integer> rank) {
        // collect weapons currently in this bucket, in planner priority order
        List<WeaponPlanner.WeaponCandidate> weapons = new ArrayList<WeaponPlanner.WeaponCandidate>();
        Map<WeaponPlanner.WeaponCandidate, String> origSlot = new HashMap<WeaponPlanner.WeaponCandidate, String>();
        for (Map.Entry<String, WeaponPlanner.WeaponCandidate> e : assignments.entrySet()) {
            for (WeaponPlanner.SlotSpec s : g.all) {
                if (s.slotId.equals(e.getKey())) {
                    weapons.add(e.getValue());
                    origSlot.put(e.getValue(), s.slotId);
                    break;
                }
            }
        }
        if (weapons.size() < 2) return null;

        Map<String, List<WeaponPlanner.WeaponCandidate>> byId = new LinkedHashMap<String, List<WeaponPlanner.WeaponCandidate>>();
        for (WeaponPlanner.WeaponCandidate c : weapons) {
            List<WeaponPlanner.WeaponCandidate> l = byId.get(c.weaponId);
            if (l == null) {
                l = new ArrayList<WeaponPlanner.WeaponCandidate>();
                byId.put(c.weaponId, l);
            }
            l.add(c);
        }
        List<WeaponPlanner.WeaponCandidate[]> weaponPairs = new ArrayList<WeaponPlanner.WeaponCandidate[]>();
        List<WeaponPlanner.WeaponCandidate> singles = new ArrayList<WeaponPlanner.WeaponCandidate>();
        for (List<WeaponPlanner.WeaponCandidate> l : byId.values()) {
            int n = l.size();
            for (int k = 0; k + 1 < n; k += 2) {
                weaponPairs.add(new WeaponPlanner.WeaponCandidate[] { l.get(k), l.get(k + 1) });
            }
            if (n % 2 == 1) singles.add(l.get(n - 1));
        }

        Map<String, WeaponPlanner.WeaponCandidate> out = new LinkedHashMap<String, WeaponPlanner.WeaponCandidate>();
        List<WeaponPlanner.SlotSpec[]> freePairs = new ArrayList<WeaponPlanner.SlotSpec[]>(g.pairs);
        List<WeaponPlanner.SlotSpec> freeCenters = new ArrayList<WeaponPlanner.SlotSpec>(g.centers);

        // 1. identical pairs -> mirrored left/right slot pairs
        List<WeaponPlanner.WeaponCandidate[]> leftoverPairs = new ArrayList<WeaponPlanner.WeaponCandidate[]>();
        for (WeaponPlanner.WeaponCandidate[] wp : weaponPairs) {
            if (!freePairs.isEmpty()) {
                WeaponPlanner.SlotSpec[] sp = freePairs.remove(0);
                out.put(sp[0].slotId, wp[0]);
                out.put(sp[1].slotId, wp[1]);
            } else {
                leftoverPairs.add(wp);
            }
        }
        // 2. singletons -> centerline
        List<WeaponPlanner.WeaponCandidate> leftover = new ArrayList<WeaponPlanner.WeaponCandidate>();
        for (WeaponPlanner.WeaponCandidate s : singles) {
            if (!freeCenters.isEmpty()) {
                out.put(freeCenters.remove(0).slotId, s);
            } else {
                leftover.add(s);
            }
        }
        // 3. pairs with no mirror left: split across two free centerline slots when possible
        for (WeaponPlanner.WeaponCandidate[] wp : leftoverPairs) {
            if (freeCenters.size() >= 2) {
                out.put(freeCenters.remove(0).slotId, wp[0]);
                out.put(freeCenters.remove(0).slotId, wp[1]);
            } else {
                leftover.add(wp[0]);
                leftover.add(wp[1]);
            }
        }
        // 4. everything else: stay where it was if that slot is still free, otherwise fill remaining slots in order
        List<WeaponPlanner.WeaponCandidate> floating = new ArrayList<WeaponPlanner.WeaponCandidate>();
        for (WeaponPlanner.WeaponCandidate c : leftover) {
            String orig = origSlot.get(c);
            if (orig != null && !out.containsKey(orig)) {
                out.put(orig, c);
            } else {
                floating.add(c);
            }
        }
        if (!floating.isEmpty()) {
            List<WeaponPlanner.SlotSpec> remaining = new ArrayList<WeaponPlanner.SlotSpec>();
            remaining.addAll(g.unpaired);
            remaining.addAll(g.centers);
            for (WeaponPlanner.SlotSpec[] p : g.pairs) {
                remaining.add(p[0]);
                remaining.add(p[1]);
            }
            for (WeaponPlanner.WeaponCandidate c : floating) {
                WeaponPlanner.SlotSpec target = null;
                for (WeaponPlanner.SlotSpec s : remaining) {
                    if (!out.containsKey(s.slotId)) {
                        target = s;
                        break;
                    }
                }
                if (target == null) return null;
                out.put(target.slotId, c);
            }
        }

        // validity: slot compatibility and weight/size, and same weapon count
        if (out.size() != weapons.size()) return null;
        boolean changed = false;
        for (Map.Entry<String, WeaponPlanner.WeaponCandidate> e : out.entrySet()) {
            WeaponPlanner.SlotSpec slot = null;
            for (WeaponPlanner.SlotSpec s : g.all) if (s.slotId.equals(e.getKey())) { slot = s; break; }
            WeaponPlanner.WeaponCandidate c = e.getValue();
            if (slot == null) return null;
            if (c.compatibleSlotIds != null && !c.compatibleSlotIds.contains(slot.slotId)) return null;
            if (c.size.rank > slot.size.rank) return null;
            if (assignments.get(slot.slotId) != c) changed = true;
        }
        if (!changed) return null;
        // never trade a symmetric layout for a worse one
        if (score(g, out) < score(g, currentOf(g, assignments))) return null;

        Map<String, WeaponPlanner.WeaponCandidate> ordered = new LinkedHashMap<String, WeaponPlanner.WeaponCandidate>();
        for (WeaponPlanner.SlotSpec s : g.all) {
            if (out.containsKey(s.slotId)) ordered.put(s.slotId, out.get(s.slotId));
        }
        return ordered;
    }

    private static Map<String, WeaponPlanner.WeaponCandidate> currentOf(SlotGroup g, Map<String, WeaponPlanner.WeaponCandidate> assignments) {
        Map<String, WeaponPlanner.WeaponCandidate> cur = new HashMap<String, WeaponPlanner.WeaponCandidate>();
        for (WeaponPlanner.SlotSpec s : g.all) {
            WeaponPlanner.WeaponCandidate c = assignments.get(s.slotId);
            if (c != null) cur.put(s.slotId, c);
        }
        return cur;
    }

    /** Symmetry score: +2 per matched mirrored pair (same weapon), -2 per mismatched pair, -1 per half-filled pair. */
    static int score(SlotGroup g, Map<String, WeaponPlanner.WeaponCandidate> layout) {
        int s = 0;
        for (WeaponPlanner.SlotSpec[] p : g.pairs) {
            WeaponPlanner.WeaponCandidate a = layout.get(p[0].slotId);
            WeaponPlanner.WeaponCandidate b = layout.get(p[1].slotId);
            if (a != null && b != null) s += a.weaponId.equals(b.weaponId) ? 2 : -2;
            else if (a != null || b != null) s -= 1;
        }
        return s;
    }
}
