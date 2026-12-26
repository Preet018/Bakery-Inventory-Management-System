import { useState } from 'react';
import { Truck, X, MapPin, AlertCircle, Building, Factory, Briefcase, Store } from 'lucide-react';
import { GoogleMapLocationPicker } from '../address/GoogleMapLocationPicker';
import { supplierService } from '../../services/supplierService';
import { getErrorMessage, getFieldErrors } from '../../utils/apiError';
import { EMPTY_ADDRESS, formatSupplierAddress, parseSupplierAddress } from '../../utils/supplierAddress';

/** The 10 digits the server expects, from any common way of writing them ("+91 98765-43210"). */
const normalizePhone = (phone) => phone.replace(/[\s\-()+]/g, '').replace(/^(?:91|0)(?=\d{10}$)/, '');

const initialForm = (supplier) => ({
  name: supplier?.name || '',
  email: supplier?.email || '',
  phone: supplier?.phone || '',
  ...EMPTY_ADDRESS,
  ...parseSupplierAddress(supplier?.address),
});

/**
 * Registers a supplier, or edits `supplier`. `onSaveStart` runs on every attempt to save and `onSaved`
 * gets the message to show.
 */
export const SupplierFormModal = ({ supplier, onClose, onSaveStart, onSaved }) => {
  const [formData, setFormData] = useState(() => initialForm(supplier));
  const [formErrors, setFormErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [serverError, setServerError] = useState(null);

  const validateForm = () => {
    const errors = {};
    if (!formData.name.trim()) {
      errors.name = 'Supplier/Company name is required';
    }

    if (formData.email.trim()) {
      const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
      if (!emailRegex.test(formData.email.trim())) {
        errors.email = 'Please enter a valid email address';
      }
    }

    if (formData.phone.trim()) {
      if (!/^[6-9]\d{9}$/.test(normalizePhone(formData.phone))) {
        errors.phone = 'Phone number must be a valid 10-digit mobile number';
      }
    }

    if (formData.postalCode.trim()) {
      if (!/^\d{6}$/.test(formData.postalCode.trim())) {
        errors.postalCode = 'PIN code must be 6 digits';
      }
    }

    setFormErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setServerError(null);
    onSaveStart();

    if (!validateForm()) {
      return;
    }

    setSubmitting(true);
    try {
      const payload = {
        name: formData.name.trim(),
        email: formData.email.trim() || undefined,
        phone: normalizePhone(formData.phone) || undefined,
        address: formatSupplierAddress(formData) || undefined,
      };

      if (supplier) {
        await supplierService.updateSupplier(supplier.id, payload);
        onSaved(`Supplier "${payload.name}" updated successfully.`);
      } else {
        await supplierService.createSupplier(payload);
        onSaved(`Supplier "${payload.name}" registered successfully.`);
      }
    } catch (err) {
      console.error('Save supplier error:', err);
      const msg = getErrorMessage(err, 'Failed to save supplier details. Please check the fields and try again.');
      setServerError(msg);
      const fields = getFieldErrors(err);
      if (fields && Object.keys(fields).length > 0) {
        setFormErrors((prev) => ({ ...prev, ...fields }));
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-container card backoffice-modal supplier-modal-container"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-header">
          <div className="modal-header-info">
            <div className="modal-header-icon-title">
              <Truck className="text-primary" size={20} />
              <h3>
                {!supplier
                  ? 'Register New Supplier'
                  : `Edit Supplier #${supplier.id}`}
              </h3>
            </div>
            <p className="modal-subtitle">
              {!supplier
                ? 'Add vendor details and structured warehouse address for ingredient purchases'
                : `Update contact, procurement details, and warehouse address for ${supplier.name}`}
            </p>
          </div>
          <button
            onClick={onClose}
            className="modal-close-btn"
            aria-label="Close modal"
          >
            <X size={20} />
          </button>
        </div>

        {serverError && (
          <div className="error-alert">
            <AlertCircle size={16} />
            <span>{serverError}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="modal-form">
          {/* Supplier Name */}
          <div className="form-group">
            <label htmlFor="supplier-name-input">
              Supplier / Company Name *
            </label>
            <input
              id="supplier-name-input"
              type="text"
              required
              placeholder="e.g. Royal Mills & Grain Supply"
              value={formData.name}
              onChange={(e) => {
                setFormData({ ...formData, name: e.target.value });
                if (formErrors.name) {
                  setFormErrors({ ...formErrors, name: null });
                }
              }}
              className={formErrors.name ? 'input-error' : ''}
              autoFocus
            />
            {formErrors.name && (
              <span className="field-error-text">{formErrors.name}</span>
            )}
          </div>

          {/* Email & Phone Grid */}
          <div className="modal-form-grid-2">
            <div className="form-group">
              <label htmlFor="supplier-email-input">Email Address</label>
              <input
                id="supplier-email-input"
                name="email"
                type="email"
                autoComplete="email"
                placeholder="orders@supplier.com"
                value={formData.email}
                onChange={(e) => {
                  setFormData({ ...formData, email: e.target.value });
                  if (formErrors.email) {
                    setFormErrors({ ...formErrors, email: null });
                  }
                }}
                className={formErrors.email ? 'input-error' : ''}
              />
              {formErrors.email && (
                <span className="field-error-text">{formErrors.email}</span>
              )}
            </div>

            <div className="form-group">
              <label htmlFor="supplier-phone-input">Phone Number</label>
              <input
                id="supplier-phone-input"
                type="text"
                placeholder="+91 9876543210"
                value={formData.phone}
                onChange={(e) => {
                  setFormData({ ...formData, phone: e.target.value });
                  if (formErrors.phone) {
                    setFormErrors({ ...formErrors, phone: null });
                  }
                }}
                className={formErrors.phone ? 'input-error' : ''}
              />
              {formErrors.phone && (
                <span className="field-error-text">{formErrors.phone}</span>
              )}
            </div>
          </div>

          {/* Structured Address Section */}
          <div className="address-section supplier-address-section">
            <h4 className="address-section-title">
              <MapPin size={15} className="text-primary" style={{ display: 'inline', verticalAlign: 'middle', marginRight: '0.35rem' }} />
              Warehouse & Address Details
            </h4>

            {/* Address Label Pills */}
            <div className="form-group mb-3">
              <label className="form-label">Address Label *</label>
              <div className="address-label-pills">
                <button
                  type="button"
                  className={`label-pill ${formData.addressLabel === 'Warehouse' ? 'active' : ''}`}
                  onClick={() => setFormData({ ...formData, addressLabel: 'Warehouse' })}
                >
                  <Building size={14} />
                  <span>Warehouse</span>
                </button>
                <button
                  type="button"
                  className={`label-pill ${formData.addressLabel === 'Factory' ? 'active' : ''}`}
                  onClick={() => setFormData({ ...formData, addressLabel: 'Factory' })}
                >
                  <Factory size={14} />
                  <span>Factory</span>
                </button>
                <button
                  type="button"
                  className={`label-pill ${formData.addressLabel === 'Office' ? 'active' : ''}`}
                  onClick={() => setFormData({ ...formData, addressLabel: 'Office' })}
                >
                  <Briefcase size={14} />
                  <span>Office</span>
                </button>
                <button
                  type="button"
                  className={`label-pill ${formData.addressLabel === 'Store' ? 'active' : ''}`}
                  onClick={() => setFormData({ ...formData, addressLabel: 'Store' })}
                >
                  <Store size={14} />
                  <span>Store</span>
                </button>
                <button
                  type="button"
                  className={`label-pill ${formData.addressLabel === 'Other' ? 'active' : ''}`}
                  onClick={() => setFormData({ ...formData, addressLabel: 'Other' })}
                >
                  <MapPin size={14} />
                  <span>Other</span>
                </button>
              </div>

              {formData.addressLabel === 'Other' && (
                <input
                  type="text"
                  className="form-control mt-2"
                  placeholder="e.g. Distribution Hub, Flour Mill, Cold Storage"
                  value={formData.customAddressLabel}
                  onChange={(e) => setFormData({ ...formData, customAddressLabel: e.target.value })}
                  maxLength={30}
                />
              )}
            </div>

            {/* Google Places Autocomplete & Map */}
            <div className="form-group address-picker-form-group mb-3">
              <GoogleMapLocationPicker
                initialLatitude={formData.latitude}
                initialLongitude={formData.longitude}
                onLocationSelect={(loc) => {
                  setFormData((prev) => ({
                    ...prev,
                    addressLine: loc.addressLine || prev.addressLine,
                    city: loc.city || prev.city,
                    state: loc.state || prev.state,
                    postalCode: loc.postalCode || prev.postalCode,
                    latitude: typeof loc.latitude === 'number' ? loc.latitude : prev.latitude,
                    longitude: typeof loc.longitude === 'number' ? loc.longitude : prev.longitude,
                  }));
                }}
              />
            </div>

            {/* House / Flat / Block No., Street & Area */}
            <div className="form-group mb-3">
              <label htmlFor="supplier-address-line" className="form-label">
                House / Flat / Block No., Street & Area
              </label>
              <input
                id="supplier-address-line"
                type="text"
                className="form-control"
                placeholder="e.g. Unit 4, Plot 12, Industrial Estate, Andheri East"
                value={formData.addressLine}
                onChange={(e) => setFormData({ ...formData, addressLine: e.target.value })}
                maxLength={255}
              />
            </div>

            {/* Landmark (Optional) */}
            <div className="form-group mb-3">
              <label htmlFor="supplier-landmark" className="form-label">
                Landmark (Optional)
              </label>
              <input
                id="supplier-landmark"
                type="text"
                className="form-control"
                placeholder="e.g. Near Metro Station, Behind Container Depot"
                value={formData.landmark}
                onChange={(e) => setFormData({ ...formData, landmark: e.target.value })}
                maxLength={255}
              />
            </div>

            {/* City, State, PIN Code Grid */}
            <div className="address-fields-grid">
              <div className="form-group">
                <label htmlFor="supplier-city" className="form-label">City</label>
                <input
                  id="supplier-city"
                  type="text"
                  className="form-control"
                  placeholder="e.g. Mumbai"
                  value={formData.city}
                  onChange={(e) => setFormData({ ...formData, city: e.target.value })}
                  maxLength={100}
                />
              </div>

              <div className="form-group">
                <label htmlFor="supplier-state" className="form-label">State</label>
                <input
                  id="supplier-state"
                  type="text"
                  className="form-control"
                  placeholder="e.g. Maharashtra"
                  value={formData.state}
                  onChange={(e) => setFormData({ ...formData, state: e.target.value })}
                  maxLength={100}
                />
              </div>

              <div className="form-group">
                <label htmlFor="supplier-postal-code" className="form-label">PIN Code</label>
                <input
                  id="supplier-postal-code"
                  type="text"
                  className={`form-control ${formErrors.postalCode ? 'input-error' : ''}`}
                  placeholder="6-digit PIN Code"
                  value={formData.postalCode}
                  onChange={(e) => {
                    setFormData({ ...formData, postalCode: e.target.value.replace(/\D/g, '').slice(0, 6) });
                    if (formErrors.postalCode) {
                      setFormErrors({ ...formErrors, postalCode: null });
                    }
                  }}
                  maxLength={6}
                />
                {formErrors.postalCode && (
                  <span className="field-error-text">{formErrors.postalCode}</span>
                )}
              </div>
            </div>
          </div>

          <div className="modal-actions">
            <button
              type="button"
              onClick={onClose}
              className="btn-secondary"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="btn-primary"
            >
              {submitting
                ? 'Saving...'
                : !supplier
                ? 'Register Supplier'
                : 'Save Changes'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
