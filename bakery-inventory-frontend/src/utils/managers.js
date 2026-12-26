/** Whether a manager account is active; accounts sent without the flag count as active. */
export const isManagerActive = (manager) => {
  if (manager.active !== undefined) return Boolean(manager.active);
  if (manager.isActive !== undefined) return Boolean(manager.isActive);
  return true;
};
