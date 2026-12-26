import { useEffect, useState } from 'react';
import { Shield, Mail, User, CheckCircle2, Trash2, AlertTriangle, Lock } from 'lucide-react';
import { ManagerDialog } from './ManagerDialog';
import { adminService } from '../../services/adminService';
import { getErrorMessage } from '../../utils/apiError';

/**
 * Deletes a manager account for good, in three steps: the admin's own email address, the 6-digit code
 * sent to it, and a last confirmation. `onDone` gets the message to show once the account is gone.
 */
export const ManagerDeleteDialog = ({ manager, onClose, onDone }) => {
  const [state, setState] = useState({
    submitting: false,
    error: null,
    deleteStep: 1, // 1: Admin Email, 2: OTP Verification, 3: Final Confirmation
    adminEmail: '',
    maskedEmail: '',
    otp: '',
    verificationToken: '',
    resendCooldown: 0,
    resending: false,
  });

  const handleClose = () => {
    if (!state.submitting) onClose();
  };

  // Resend OTP Cooldown Timer
  useEffect(() => {
    let interval = null;
    if (state.resendCooldown > 0) {
      interval = setInterval(() => {
        setState((prev) => {
          if (prev.resendCooldown <= 1) {
            return { ...prev, resendCooldown: 0 };
          }
          return { ...prev, resendCooldown: prev.resendCooldown - 1 };
        });
      }, 1000);
    }
    return () => {
      if (interval) clearInterval(interval);
    };
  }, [state.resendCooldown]);

  // Step 1: Request OTP for Deletion
  const handleRequestDeleteOtp = async (e) => {
    if (e) e.preventDefault();
    const { adminEmail } = state;
    if (!adminEmail || !adminEmail.trim()) {
      setState((prev) => ({
        ...prev,
        error: 'Please enter your registered administrator email address.',
      }));
      return;
    }

    setState((prev) => ({ ...prev, submitting: true, error: null }));

    try {
      const res = await adminService.requestDeletionOtp(manager.id, adminEmail.trim());
      setState((prev) => ({
        ...prev,
        submitting: false,
        deleteStep: 2,
        maskedEmail: res.maskedEmail || 'your registered email',
        error: null,
        resendCooldown: 60,
      }));
    } catch (err) {
      console.error('Failed to request deletion OTP:', err);
      const errMsg = getErrorMessage(err, 'Failed to verify email and dispatch verification code. Please check the entered email.');
      setState((prev) => ({ ...prev, submitting: false, error: errMsg }));
    }
  };

  // Step 2: Resend Deletion OTP
  const handleResendDeleteOtp = async () => {
    if (state.resendCooldown > 0 || state.resending) return;
    const { adminEmail } = state;

    setState((prev) => ({ ...prev, resending: true, error: null }));

    try {
      const res = await adminService.requestDeletionOtp(manager.id, adminEmail.trim());
      setState((prev) => ({
        ...prev,
        resending: false,
        maskedEmail: res.maskedEmail || prev.maskedEmail,
        resendCooldown: 60,
        error: null,
      }));
    } catch (err) {
      console.error('Failed to resend deletion OTP:', err);
      const errMsg = getErrorMessage(err, 'Failed to resend verification code. Please wait before trying again.');
      setState((prev) => ({ ...prev, resending: false, error: errMsg }));
    }
  };

  // Step 2: Verify Deletion OTP
  const handleVerifyDeleteOtp = async (e) => {
    if (e) e.preventDefault();
    const { otp } = state;
    if (!otp || otp.trim().length !== 6) {
      setState((prev) => ({
        ...prev,
        error: 'Please enter the complete 6-digit verification code.',
      }));
      return;
    }

    setState((prev) => ({ ...prev, submitting: true, error: null }));

    try {
      const res = await adminService.verifyDeletionOtp(manager.id, otp.trim());
      setState((prev) => ({
        ...prev,
        submitting: false,
        deleteStep: 3,
        verificationToken: res.verificationToken,
        error: null,
      }));
    } catch (err) {
      console.error('Failed to verify deletion OTP:', err);
      const errMsg = getErrorMessage(err, 'Invalid or expired verification code. Please check and try again.');
      setState((prev) => ({ ...prev, submitting: false, error: errMsg }));
    }
  };

  // Step 3: Final Permanent Deletion Execution
  const handleFinalDeleteExecution = async () => {
    const { verificationToken } = state;
    if (!verificationToken) {
      setState((prev) => ({
        ...prev,
        error: 'Missing deletion authorization token. Please restart verification.',
      }));
      return;
    }

    setState((prev) => ({ ...prev, submitting: true, error: null }));

    try {
      await adminService.confirmDeleteInventoryManager(manager.id, verificationToken);
      onDone(`Inventory Manager "${manager.username}" was permanently deleted.`);
    } catch (err) {
      console.error('Failed to permanently delete manager:', err);
      const errMsg = getErrorMessage(err, 'Failed to execute permanent deletion.');
      setState((prev) => ({ ...prev, submitting: false, error: errMsg }));
    }
  };

  const heading = {
    1: {
      icon: (
        <div className="header-icon-box icon-admin">
          <Shield style={{ color: '#1D4ED8' }} size={20} />
        </div>
      ),
      title: 'Admin Email Verification (Step 1 of 3)',
      subtitle: 'Confirm administrator identity before requesting deletion OTP',
    },
    2: {
      icon: (
        <div className="header-icon-box icon-admin">
          <Lock style={{ color: '#1D4ED8' }} size={20} />
        </div>
      ),
      title: 'Enter Verification Code (Step 2 of 3)',
      subtitle: `6-digit verification code sent to ${state.maskedEmail}`,
    },
    3: {
      icon: (
        <div className="header-icon-box icon-red">
          <AlertTriangle className="text-danger" size={20} />
        </div>
      ),
      title: 'Confirm Permanent Deletion (Step 3 of 3)',
      subtitle: 'Review verified authorization and permanently delete account',
    },
  }[state.deleteStep];

  return (
    <ManagerDialog {...heading} error={state.error} submitting={state.submitting} onClose={handleClose}>
      {state.deleteStep === 1 ? (
        /* ===================================================
           STEP 1: ADMIN EMAIL CONFIRMATION
           =================================================== */
        <form onSubmit={handleRequestDeleteOtp} className="modal-form">
          <div className="target-manager-card mb-3" style={{ background: '#FFFDF9', border: '1.5px solid #FDE68A', borderRadius: '10px', padding: '0.9rem 1.15rem', boxShadow: '0 2px 6px rgba(120, 53, 15, 0.04)' }}>
            <div className="flex items-center justify-between gap-2 mb-1.5 flex-wrap">
              <div className="flex items-center gap-2">
                <div style={{ width: '28px', height: '28px', borderRadius: '6px', background: '#FEF3C7', border: '1px solid #FDE68A', display: 'flex', alignItems: 'center', justifyContent: 'center', color: '#D97706', flexShrink: 0 }}>
                  <User size={15} />
                </div>
                <span className="font-bold" style={{ color: '#451A03', fontSize: '1rem' }}>{manager.username}</span>
                <span style={{ fontSize: '0.74rem', fontWeight: '700', padding: '2px 8px', borderRadius: '9999px', background: '#FEF3C7', color: '#B45309', border: '1px solid #FDE68A', letterSpacing: '0.02em' }}>
                  #{manager.id}
                </span>
              </div>
              <span style={{ fontSize: '0.72rem', fontWeight: '700', textTransform: 'uppercase', padding: '2px 8px', borderRadius: '9999px', background: '#FEF3C7', color: '#92400E', border: '1px solid #FDE68A' }}>
                Inventory Manager
              </span>
            </div>
            <div className="text-sm" style={{ color: '#6B7280', display: 'flex', alignItems: 'center', gap: '0.45rem', marginTop: '6px' }}>
              <Mail size={14} style={{ color: '#9CA3AF' }} />
              <span>{manager.email || 'No email assigned'}</span>
            </div>
          </div>

          <div className="warning-banner mb-3" style={{ backgroundColor: '#FEF2F2', border: '1px solid #F87171', color: '#991B1B', padding: '0.75rem', borderRadius: '6px', fontSize: '0.85rem' }}>
            <strong>Permanent Action:</strong> To permanently delete this Inventory Manager, please enter your registered administrator email address. A 6-digit OTP will be dispatched to authorize this specific deletion.
          </div>

          <div className="form-group mb-4">
            <label htmlFor="admin-verify-email" className="font-semibold text-sm">
              Registered Administrator Email Address *
            </label>
            <div className="input-with-icon">
              <Mail size={18} className="input-icon" />
              <input
                id="admin-verify-email"
                name="email"
                type="email"
                autoComplete="email"
                required
                placeholder="Enter your admin email (e.g. fragy2002op@gmail.com)"
                value={state.adminEmail}
                onChange={(e) => setState((prev) => ({ ...prev, adminEmail: e.target.value }))}
                disabled={state.submitting}
                style={{ paddingLeft: '46px' }}
                autoFocus
              />
            </div>
            <span className="field-hint text-xs text-muted">
              Must match the email address of your current logged-in administrator account.
            </span>
          </div>

          <div className="modal-actions">
            <button
              type="button"
              onClick={handleClose}
              disabled={state.submitting}
              className="btn-secondary"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={state.submitting || !state.adminEmail.trim()}
              className="btn-primary"
            >
              <Shield size={16} />
              <span>{state.submitting ? 'Sending Code...' : 'Send Verification OTP'}</span>
            </button>
          </div>
        </form>
      ) : state.deleteStep === 2 ? (
        /* ===================================================
           STEP 2: OTP VERIFICATION
           =================================================== */
        <form onSubmit={handleVerifyDeleteOtp} className="modal-form">
          <div className="target-manager-card mb-3" style={{ background: '#FFFDF9', border: '1.5px solid #FDE68A', borderRadius: '10px', padding: '0.9rem 1.15rem', boxShadow: '0 2px 6px rgba(120, 53, 15, 0.04)' }}>
            <div className="flex items-center justify-between gap-2 flex-wrap">
              <div className="flex items-center gap-2">
                <div style={{ width: '28px', height: '28px', borderRadius: '6px', background: '#FEF3C7', border: '1px solid #FDE68A', display: 'flex', alignItems: 'center', justifyContent: 'center', color: '#D97706', flexShrink: 0 }}>
                  <User size={15} />
                </div>
                <span className="font-bold" style={{ color: '#451A03', fontSize: '1rem' }}>{manager.username}</span>
                <span style={{ fontSize: '0.74rem', fontWeight: '700', padding: '2px 8px', borderRadius: '9999px', background: '#FEF3C7', color: '#B45309', border: '1px solid #FDE68A', letterSpacing: '0.02em' }}>
                  #{manager.id}
                </span>
              </div>
              <span className="text-xs font-semibold px-2.5 py-0.5 rounded bg-blue-50 text-blue-700 border border-blue-200">
                Step 2: Enter Code
              </span>
            </div>
          </div>

          <div className="info-banner mb-3" style={{ backgroundColor: '#EFF6FF', border: '1px solid #93C5FD', color: '#1E40AF', padding: '0.75rem', borderRadius: '6px', fontSize: '0.85rem' }}>
            A 6-digit verification code has been dispatched to <strong>{state.maskedEmail}</strong>. Enter the code below to authorize permanent deletion of manager #{manager.id}.
          </div>

          <div className="form-group mb-2">
            <label htmlFor="admin-deletion-otp" className="font-semibold text-sm">
              6-Digit Verification Code *
            </label>
            <div className="input-with-icon">
              <Lock size={18} className="input-icon" />
              <input
                id="admin-deletion-otp"
                type="text"
                required
                maxLength={6}
                placeholder="000000"
                value={state.otp}
                onChange={(e) => setState((prev) => ({ ...prev, otp: e.target.value.replace(/\D/g, '') }))}
                disabled={state.submitting}
                style={{ paddingLeft: '46px', letterSpacing: '4px', fontWeight: 'bold', fontSize: '1.1rem' }}
                autoFocus
              />
            </div>
          </div>

          <div className="flex items-center justify-between mb-4 text-xs">
            <span className="text-muted">Code expires in 5 minutes</span>
            <button
              type="button"
              onClick={handleResendDeleteOtp}
              disabled={state.resendCooldown > 0 || state.resending || state.submitting}
              className="btn-link"
              style={{ background: 'none', border: 'none', color: state.resendCooldown > 0 ? '#9CA3AF' : 'var(--color-primary)', cursor: state.resendCooldown > 0 ? 'not-allowed' : 'pointer', fontWeight: 600, padding: 0 }}
            >
              {state.resending ? (
                'Resending code...'
              ) : state.resendCooldown > 0 ? (
                `Resend code in ${state.resendCooldown}s`
              ) : (
                'Resend Verification Code'
              )}
            </button>
          </div>

          <div className="modal-actions">
            <button
              type="button"
              onClick={handleClose}
              disabled={state.submitting}
              className="btn-secondary"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={state.submitting || state.otp.trim().length !== 6}
              className="btn-primary"
            >
              <CheckCircle2 size={16} />
              <span>{state.submitting ? 'Verifying...' : 'Verify OTP'}</span>
            </button>
          </div>
        </form>
      ) : (
        /* ===================================================
           STEP 3: FINAL DELETION CONFIRMATION
           =================================================== */
        <div className="deletion-step-3">
          <div className="success-banner mb-3" style={{ backgroundColor: '#ECFDF5', border: '1px solid #6EE7B7', color: '#065F46', padding: '0.75rem', borderRadius: '6px', fontSize: '0.85rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
            <CheckCircle2 size={18} className="text-success flex-shrink-0" />
            <span><strong>Identity Verified:</strong> Administrator authorization token generated for this deletion operation.</span>
          </div>

          <div className="mb-3" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
            <span style={{ color: '#4B5563' }}>You are about to permanently delete Inventory Manager:</span>
            <strong style={{ color: '#451A03', fontSize: '1.02rem' }}>{manager.username}</strong>
            <span style={{ fontSize: '0.75rem', fontWeight: '700', padding: '2px 7px', borderRadius: '9999px', background: '#FEF3C7', color: '#B45309', border: '1px solid #FDE68A' }}>
              #{manager.id}
            </span>
          </div>

          <div className="warning-banner mb-4" style={{ backgroundColor: '#FEF2F2', border: '1px solid #F87171', color: '#991B1B', padding: '0.75rem', borderRadius: '6px', fontSize: '0.85rem' }}>
            <strong>Permanent Deletion:</strong> The manager account, stock operation permissions, and associated records will be permanently removed from the database.
          </div>

          <div className="modal-actions">
            <button
              type="button"
              onClick={handleClose}
              disabled={state.submitting}
              className="btn-secondary"
            >
              Cancel
            </button>
            <button
              type="button"
              onClick={handleFinalDeleteExecution}
              disabled={state.submitting}
              className="btn-danger"
            >
              <Trash2 size={16} />
              <span>{state.submitting ? 'Deleting Permanently...' : 'Permanently Delete'}</span>
            </button>
          </div>
        </div>
      )}
    </ManagerDialog>
  );
};
