/** ₹1,23,456.50 with Indian digit grouping. */
export const formatMoney = (amount) =>
  `₹${Number(amount || 0).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

/** For large standalone figures: drops the paise from ₹10,000 up. */
export const formatMoneyRounded = (amount) =>
  Number(amount) >= 10000 ? `₹${Math.round(amount).toLocaleString('en-IN')}` : formatMoney(amount);

/** A plain date ("2026-12-26") has no time zone, so it is read as local midnight to show the same day everywhere. */
export const parseDay = (day) => new Date(`${day}T00:00:00`);

export const formatDay = (day) => parseDay(day).toLocaleDateString();

export const formatUnits = (count) => `${count} ${count === 1 ? 'unit' : 'units'}`;
