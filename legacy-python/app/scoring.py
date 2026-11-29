from collections import Counter

SCORING_VERSION = "1.0"


def group_score(checks: list[dict]) -> dict:
    counts = Counter(c["status"] for c in checks)
    measured = counts["pass"] + counts["fail"]
    applicable = measured + counts["unknown"]
    return {
        "score": round(100 * counts["pass"] / measured, 2) if measured else None,
        "measured_checks": measured,
        "unknown_checks": counts["unknown"],
        "applicable_checks": applicable,
        "advisory_checks": counts["advisory"],
        "na_checks": counts["na"],
        "provisional": counts["unknown"] > 0,
    }


def summarize(groups: list[dict], *, truncated=False) -> dict:
    summaries = [group_score(g["checks"]) for g in groups]
    values = [s["score"] for s in summaries if s["score"] is not None]
    applicable = sum(s["applicable_checks"] > 0 for s in summaries)
    measured = sum(s["measured_checks"] for s in summaries)
    unknown = sum(s["unknown_checks"] for s in summaries)
    return {
        "score": round(sum(values) / len(values), 2) if values else None,
        "measured_groups": len(values),
        "applicable_groups": applicable,
        "measured_checks": measured,
        "unknown_checks": unknown,
        "applicable_checks": measured + unknown,
        "provisional": truncated or unknown > 0 or len(values) < applicable,
        "coverage_percent": round(100 * measured / (measured + unknown), 1)
        if measured + unknown
        else None,
        "scoring_version": SCORING_VERSION,
    }
