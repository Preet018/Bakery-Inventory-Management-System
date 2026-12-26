import { useState } from 'react';
import { Shield, UserPlus, X, Mail, User, AlertCircle, Lock } from 'lucide-react';
import { adminService } from '../../services/adminService';
import { getErrorMessage } from '../../utils/apiError';

/**
 * Creates an inventory manager account. The page keeps the typed `form`, so closing the dialog by
 * mistake loses nothing. `onRegistered` gets the message to show.
 */
export const RegisterManagerModal = ({ form, onFormChange, onClose, onRegistered }) => {
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);

  const handleChange = (e) => {
    onFormChange({ ...form, [e.target.name]: e.target.value });
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);

    try {
      const msg = await adminService.registerInventoryManager(form);
      onRegistered(
        msg ||
          `Inventory Manager "${form.username}" registered successfully! They must verify their email before logging in.`
      );
    } catch (err) {
      console.error('Registration failed:', err);
      setError(getErrorMessage(err, 'Failed to register Inventory Manager. Please verify the entered details.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={() => !submitting && onClose()}>
      <div
        className="modal-container card backoffice-modal"
        onClick={(e) => e.stopPropagation()}
        style={{ maxWidth: '560px' }}
      >
        <div className="modal-header">
          <div className="modal-header-icon-title">
            <Shield size={22} className="text-primary" />
            <div>
              <h3>Register Inventory Manager</h3>
              <div className="modal-subtitle">
                Create staff credentials with access to stock operations and procurement
              </div>
            </div>
          </div>
          <button
            onClick={() => !submitting && onClose()}
            className="modal-close-btn"
            aria-label="Close modal"
          >
            <X size={20} />
          </button>
        </div>

        {error && (
          <div className="error-alert mb-3">
            <AlertCircle size={16} />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="modal-form">
          <div className="form-group">
            <label htmlFor="reg-username">Username *</label>
            <div className="input-with-icon">
              <User size={18} className="input-icon" />
              <input
                id="reg-username"
                type="text"
                name="username"
                required
                minLength={3}
                maxLength={50}
                placeholder="e.g. manager_sarah"
                value={form.username}
                onChange={handleChange}
                disabled={submitting}
                style={{ paddingLeft: '46px' }}
              />
            </div>
            <span className="field-hint">3–50 characters, unique username</span>
          </div>

          <div className="form-group">
            <label htmlFor="reg-email">Work Email Address *</label>
            <div className="input-with-icon">
              <Mail size={18} className="input-icon" />
              <input
                id="reg-email"
                type="email"
                name="email"
                autoComplete="email"
                required
                placeholder="manager@bakery.com"
                value={form.email}
                onChange={handleChange}
                disabled={submitting}
                style={{ paddingLeft: '46px' }}
              />
            </div>
            <span className="field-hint">A verification OTP will be sent to this email.</span>
          </div>

          <div className="form-group">
            <label htmlFor="reg-password">Initial Password *</label>
            <div className="input-with-icon">
              <Lock size={18} className="input-icon" />
              <input
                id="reg-password"
                type="password"
                name="password"
                required
                minLength={8}
                maxLength={100}
                placeholder="Min 8 characters"
                value={form.password}
                onChange={handleChange}
                disabled={submitting}
                style={{ paddingLeft: '46px' }}
              />
            </div>
            <span className="field-hint">Must be between 8 and 100 characters</span>
          </div>

          <div className="modal-actions">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="btn-secondary"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="btn-primary"
            >
              <UserPlus size={16} />
              <span>{submitting ? 'Registering Manager...' : 'Register Manager'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
