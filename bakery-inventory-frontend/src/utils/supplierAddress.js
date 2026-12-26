/**
 * Suppliers have a single address text, such as "[Warehouse] Unit 4, Near Metro, Mumbai, Maharashtra, PIN: 400093".
 * The form edits its parts, so it is taken apart when the form opens and put together again on saving.
 */

// Mumbai: where the map starts when an address has no position
const DEFAULT_LATITUDE = 19.0760;
const DEFAULT_LONGITUDE = 72.8777;

// A part of the address that starts with one of these is its landmark
const LANDMARK = /^(?:Near by|Near|Opposite|Behind|Beside|Adj to|Landmark)\b/i;

const STANDARD_LABELS = ['Warehouse', 'Factory', 'Office', 'Store'];

export const EMPTY_ADDRESS = {
  addressLabel: 'Warehouse',
  customAddressLabel: '',
  addressLine: '',
  landmark: '',
  city: '',
  state: '',
  postalCode: '',
  latitude: DEFAULT_LATITUDE,
  longitude: DEFAULT_LONGITUDE,
};

/** The parts of a stored address, or null when there is none. */
export const parseSupplierAddress = (rawAddress) => {
  if (!rawAddress) return null;
  const trimmed = rawAddress.trim();

  // Check if stored as JSON
  if (trimmed.startsWith('{') && trimmed.endsWith('}')) {
    try {
      const parsed = JSON.parse(trimmed);
      const isStdLabel = STANDARD_LABELS.includes(parsed.label);
      return {
        addressLabel: isStdLabel ? parsed.label : (parsed.label ? 'Other' : 'Warehouse'),
        customAddressLabel: isStdLabel ? '' : (parsed.label || ''),
        addressLine: parsed.addressLine || '',
        landmark: parsed.landmark || '',
        city: parsed.city || '',
        state: parsed.state || '',
        postalCode: parsed.postalCode || '',
        latitude: typeof parsed.latitude === 'number' ? parsed.latitude : DEFAULT_LATITUDE,
        longitude: typeof parsed.longitude === 'number' ? parsed.longitude : DEFAULT_LONGITUDE,
      };
    } catch {
      // fallback to plain text parsing
    }
  }

  let label = 'Warehouse';
  let customLabel = '';
  let content = trimmed;

  // Extract [Label] if prefix exists
  const labelMatch = content.match(/^\[(.*?)\]\s*/);
  if (labelMatch) {
    const extracted = labelMatch[1].trim();
    if (STANDARD_LABELS.includes(extracted)) {
      label = extracted;
    } else if (extracted) {
      label = 'Other';
      customLabel = extracted;
    }
    content = content.slice(labelMatch[0].length).trim();
  }

  // Extract PIN code if present
  let postalCode = '';
  const pinMatch = content.match(/(?:PIN|Pin|Postal Code|Postal|Zip)[:\s]*([0-9]{5,6})/i);
  if (pinMatch) {
    postalCode = pinMatch[1];
    content = content.replace(pinMatch[0], '').trim();
  }

  const allParts = content.split(',').map((p) => p.trim()).filter(Boolean);

  // Take the landmark out of the rest. Addresses saved by earlier versions can hold it several times
  // ("Near Metro, Near Near Metro"), so repeats are dropped.
  const landmarks = allParts
    .filter((p) => LANDMARK.test(p))
    .map((p) => p.replace(/^(?:Near\s+)+(?=(?:Near by|Near|Opposite|Behind|Beside|Adj to|Landmark)\b)/i, ''));
  const landmark = [...new Set(landmarks)].join(', ');

  const parts = allParts.filter((p) => !LANDMARK.test(p));
  let city = '';
  let state = '';
  let addressLine = parts.join(', ');

  if (parts.length >= 3) {
    state = parts[parts.length - 1];
    city = parts[parts.length - 2];
    addressLine = parts.slice(0, parts.length - 2).join(', ');
  } else if (parts.length === 2) {
    city = parts[1];
    addressLine = parts[0];
  }

  return {
    addressLabel: label,
    customAddressLabel: customLabel,
    addressLine,
    landmark,
    city,
    state,
    postalCode,
    latitude: DEFAULT_LATITUDE,
    longitude: DEFAULT_LONGITUDE,
  };
};

/** The address text to store for the parts in the form; empty parts are left out. */
export const formatSupplierAddress = (form) => {
  const label =
    form.addressLabel === 'Other'
      ? (form.customAddressLabel.trim() || 'Facility')
      : form.addressLabel;
  const landmark = form.landmark.trim();

  const parts = [
    form.addressLine.trim(),
    landmark && !LANDMARK.test(landmark) ? `Near ${landmark}` : landmark,
    form.city.trim(),
    form.state.trim(),
    form.postalCode.trim() ? `PIN: ${form.postalCode.trim()}` : null,
  ].filter(Boolean);

  return [label ? `[${label}]` : null, parts.join(', ')].filter(Boolean).join(' ');
};
