#!/usr/bin/env python3
"""Графики отчёта ЛР 4 по данным из data/ (их собирает measure.sh).

  plots/scaling.png   время выполнения от числа партиций: уровни 1 и 2, для сравнения уровень 0 (только запуск)
  plots/shuffle.png   записи в журнале shuffle на уровнях 1, 2 и 4

Попутно печатает таблицы из README.
"""
import csv
from collections import defaultdict
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt

REPORT = Path(__file__).resolve().parents[1]
DATA = REPORT / "data"
PLOTS = REPORT / "plots"
PLOTS.mkdir(exist_ok=True)

PARTITIONS = (1, 2, 4, 8, 16)
MAP_WORKERS = (1, 2, 4, 8, 16)
CHUNKS = 150  # на уровне 2 каждая категория даёт одну запись с пачки


def runs(name, *keys):
    """Строки CSV из data/name, сгруппированные по колонкам keys: {(значения keys): [строки запусков]}."""
    groups = defaultdict(list)
    with open(DATA / name) as file:
        for row in csv.DictReader(file):
            groups[tuple(int(row[key]) for key in keys)].append(row)
    return groups


def mean(values):
    values = list(values)
    return sum(values) / len(values)


def spread(values):
    low, high = min(values), max(values)
    return f"{low:.0f}" if low == high else f"{low:.0f}–{high:.0f}"


def table(header, lines):
    print("| " + " | ".join(str(cell) for cell in header) + " |")
    print("|" + "---|" * len(header))
    for line in lines:
        print("| " + " | ".join(str(cell) for cell in line) + " |")
    print()


# ----- график 1: время от числа партиций ----------------------------------------
scale = runs("scale.csv", "level", "partitions")
times = {point: [int(row["ms"]) for row in group] for point, group in scale.items()}
averages = {point: mean(values) for point, values in times.items()}

table(["время, мс", *PARTITIONS],
      [[name, *(f"{averages[level, p]:.0f}" for p in PARTITIONS)]
       for level, name in ((0, "уровень 0 (только подключение)"), (1, "уровень 1"), (2, "уровень 2"))])

fig, ax = plt.subplots(figsize=(7.5, 5))
for level, label, color, marker in ((1, "Level 1: one append per order", "#1f77b4", "o"),
                                    (2, "Level 2: combiner", "#d62728", "s")):
    values = [times[level, p] for p in PARTITIONS]
    means = [mean(point) for point in values]
    ax.errorbar(PARTITIONS, means,
                yerr=[[m - min(v) for m, v in zip(means, values)], [max(v) - m for m, v in zip(means, values)]],
                fmt=marker + "-", color=color, capsize=3, label=label)
ax.plot(PARTITIONS, [averages[0, p] for p in PARTITIONS], "--", color="#777777", label="Level 0: startup only")
ax.set_xscale("log", base=2)
ax.set_xticks(PARTITIONS, [str(p) for p in PARTITIONS])
ax.minorticks_off()
ax.set_xlabel("partitions P (4 map workers)")
ax.set_ylabel("wall time, ms (mean of 3, whiskers = min and max)")
ax.set_title("Lab 4: run time vs number of partitions")
ax.grid(True, alpha=0.3)
ax.legend()
fig.tight_layout()
fig.savefig(PLOTS / "scaling.png", dpi=150)
plt.close(fig)

workers = {point[0]: [int(row["ms"]) for row in group]
           for point, group in runs("map-workers.csv", "map_workers").items()}
table(["map-воркеров (уровень 1, 4 партиции)", *MAP_WORKERS],
      [["время, мс", *(f"{mean(workers[m]):.0f}" for m in MAP_WORKERS)]])

phases = runs("phases.csv", "level", "partitions")


def stage(level, column):
    return [mean(int(row[column]) for row in phases[level, p]) for p in PARTITIONS]


def python_start(level):
    return [wall - stage(level, "map_ms")[i] - stage(level, "reduce_ms")[i] - stage(level, "exit_ms")[i]
            for i, wall in enumerate(stage(level, "wall_ms"))]


table(["этап, мс (среднее из 3, диапазон по P = 1…16)", "уровень 1", "уровень 2"],
      [[name, *(spread(values(level)) for level in (1, 2))]
       for name, values in (("запуск Python, датасета и JVM (до первого запроса)", python_start),
                            ("map (до последнего ACK)", lambda level: stage(level, "map_ms")),
                            ("reduce после map (до последнего RESULT)", lambda level: stage(level, "reduce_ms")),
                            ("выход JVM и стенда", lambda level: stage(level, "exit_ms")),
                            ("весь прогон", lambda level: stage(level, "wall_ms")))])

categories = {p: [int(n) // CHUNKS for n in scale[2, p][0]["per_partition"].split()] for p in PARTITIONS}
table(["категорий на партицию", *PARTITIONS],
      [["распределение", *(", ".join(map(str, categories[p])) for p in PARTITIONS)],
       ["в самой загруженной", *(max(categories[p]) for p in PARTITIONS)]])

# ----- график 2: записи в shuffle ------------------------------------------------
shuffle = {point[0]: group[0] for point, group in runs("shuffle.csv", "level").items()}
table(["уровень", "записей в shuffle", "в DLQ", "уникальных в DLQ", "повторных выдач"],
      [[level, row["shuffle"], row["dlq"], row["dlq_unique"], row["redeliveries"]]
       for level, row in sorted(shuffle.items())])

levels = (1, 2, 4)
colors = ("#1f77b4", "#2ca02c", "#ff7f0e")
records = [int(shuffle[level]["shuffle"]) for level in levels]
fig, (left, right) = plt.subplots(1, 2, figsize=(11, 4.5))
bars = left.bar([f"Level {level}" for level in levels], records, color=colors)
left.bar_label(bars, [f"{value:,}".replace(",", " ") for value in records], padding=3)
left.set_ylim(0, records[0] * 1.15)
left.set_ylabel("records in the shuffle log")
left.set_title(f"Shuffle records ({records[0] / records[1]:.1f}x fewer with the combiner)")
extra = [int(shuffle[level]["shuffle"]) - records[1] for level in (2, 4)]
bars = right.bar(["Level 2", "Level 4"], extra, color=colors[1:])
right.bar_label(bars, [f"+{value}" for value in extra], padding=3)
right.set_ylim(0, max(extra) * 1.2 + 1)
right.set_title("Records on top of Level 2: chunks re-delivered after a break")
fig.tight_layout()
fig.savefig(PLOTS / "shuffle.png", dpi=150)
plt.close(fig)

print("Графики:", PLOTS)
