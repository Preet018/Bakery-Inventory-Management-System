import React, { useState } from 'react';
import { formatMoney, parseDay } from '../../utils/format';
import './RevenueChart.css';

const MAX_DAY_LABELS = 6;

const shortDay = (day) => parseDay(day).toLocaleDateString(undefined, { day: 'numeric', month: 'short' });

/** Round steps (1, 2 or 5 times a power of ten) from zero to just past the highest value. */
const scaleFor = (highest) => {
  const roughStep = Math.max(highest, 1) / 4;
  const power = 10 ** Math.floor(Math.log10(roughStep));
  const step = Math.max(1, [1, 2, 5, 10].map((n) => n * power).find((n) => n >= roughStep));
  const count = Math.max(1, Math.ceil(highest / step));
  return Array.from({ length: count + 1 }, (_, i) => i * step);
};

/** Shortened with the Indian units once the axis reaches ₹10,000. */
const axisLabel = (value, top) => {
  if (top >= 1e7) return `₹${value / 1e7}Cr`;
  if (top >= 1e5) return `₹${value / 1e5}L`;
  if (top >= 1e4) return `₹${value / 1e3}K`;
  return `₹${value.toLocaleString('en-IN')}`;
};

/**
 * Revenue per day as columns. Point at a day, or focus the chart and use the arrow keys, to read it.
 *
 * @param {Array} days - { date, revenue, orders } for each day, oldest first
 */
export const RevenueChart = ({ days }) => {
  const [activeIndex, setActiveIndex] = useState(null);

  const highest = Math.max(...days.map((day) => Number(day.revenue)));
  const ticks = scaleFor(highest);
  const top = ticks[ticks.length - 1];
  const labelEvery = Math.ceil(days.length / MAX_DAY_LABELS);
  // Middle of a day's column, as a share of the plot's width
  const middleOf = (index) => ((index + 0.5) / days.length) * 100;

  // The period can shrink while a day is active.
  const active = activeIndex === null ? null : days[activeIndex];

  const handlePointer = (event) => {
    const { left, width } = event.currentTarget.getBoundingClientRect();
    const index = Math.floor(((event.clientX - left) / width) * days.length);
    setActiveIndex(Math.min(days.length - 1, Math.max(0, index)));
  };

  const handleKeyDown = (event) => {
    const last = days.length - 1;
    const current = Math.min(activeIndex ?? last, last);
    const next = {
      ArrowLeft: Math.max(0, current - 1),
      ArrowRight: Math.min(last, current + 1),
      Home: 0,
      End: last,
    }[event.key];
    if (next === undefined) return;

    event.preventDefault();
    setActiveIndex(next);
  };

  return (
    <div className="revenue-chart">
      <div className="revenue-chart-scale" aria-hidden="true">
        {ticks.map((tick) => (
          <span key={tick}>
            {axisLabel(tick, top)}
            <span style={{ bottom: `${(tick / top) * 100}%` }}>{axisLabel(tick, top)}</span>
          </span>
        ))}
      </div>

      <div
        className="revenue-chart-plot"
        role="img"
        tabIndex={0}
        aria-label={`Revenue by day, ${shortDay(days[0].date)} to ${shortDay(days[days.length - 1].date)}. The highest day brought in ${formatMoney(highest)}.`}
        onPointerMove={handlePointer}
        onPointerDown={handlePointer}
        onPointerLeave={() => setActiveIndex(null)}
        onFocus={() => setActiveIndex((index) => index ?? days.length - 1)}
        onBlur={() => setActiveIndex(null)}
        onKeyDown={handleKeyDown}
      >
        {ticks.map((tick) => (
          <div key={tick} className="revenue-chart-gridline" style={{ bottom: `${(tick / top) * 100}%` }} />
        ))}

        <div className="revenue-chart-columns">
          {days.map((day, index) => (
            <div key={day.date} className={`revenue-chart-column ${index === activeIndex ? 'active' : ''}`}>
              <div className="revenue-chart-bar" style={{ height: `${(Number(day.revenue) / top) * 100}%` }} />
            </div>
          ))}
        </div>

        {active && (
          <div
            className="revenue-chart-tooltip"
            // Shifted by its own share of the width, so it never leaves the plot
            style={{ left: `${middleOf(activeIndex)}%`, transform: `translateX(-${middleOf(activeIndex)}%)` }}
          >
            <strong>{formatMoney(active.revenue)}</strong>
            {shortDay(active.date)} &bull; {active.orders} {active.orders === 1 ? 'order' : 'orders'}
          </div>
        )}
      </div>

      <div className="revenue-chart-days" aria-hidden="true">
        {days.map((day, index) => {
          // Counted back from today, so today always has its label
          const daysAgo = days.length - 1 - index;
          if (daysAgo % labelEvery !== 0) return null;

          return (
            <span
              key={day.date}
              className={(daysAgo / labelEvery) % 2 === 1 ? 'wide-only' : undefined}
              style={{ left: `${middleOf(index)}%` }}
            >
              {shortDay(day.date)}
            </span>
          );
        })}
      </div>
    </div>
  );
};
