import { RefreshCw, CheckCircle2, XCircle, Clock, Package } from 'lucide-react';

/**
 * Metadata definitions for Order Statuses & Transitions
 */
export const ORDER_STATUS_META = {
  // Unpaid orders can still be cancelled
  PENDING_PAYMENT: {
    label: 'Pending Payment',
    badgeClass: 'badge-order-placed',
    icon: <Clock size={13} />,
    description: 'Awaiting customer payment completion',
    nextAction: null,
    allowCancel: true,
  },
  PLACED: {
    label: 'Placed',
    badgeClass: 'badge-order-placed',
    icon: <Clock size={13} />,
    description: 'New order received, pending confirmation',
    nextAction: {
      targetStatus: 'CONFIRMED',
      actionLabel: 'Confirm Order',
      btnClass: 'btn-primary',
      description: 'Confirm order and prepare for baking',
    },
    allowCancel: true,
  },
  CONFIRMED: {
    label: 'Confirmed',
    badgeClass: 'badge-order-confirmed',
    icon: <CheckCircle2 size={13} />,
    description: 'Order confirmed and queued for preparation',
    nextAction: {
      targetStatus: 'PROCESSING',
      actionLabel: 'Start Processing',
      btnClass: 'btn-warning',
      description: 'Move order into baking / preparation',
    },
    // Allow cancellation for CONFIRMED orders before baking/processing begins
    allowCancel: true,
  },
  PROCESSING: {
    label: 'Preparing / Processing',
    badgeClass: 'badge-order-processing',
    icon: <RefreshCw size={13} />,
    description: 'Items are being baked and packed',
    nextAction: {
      targetStatus: 'READY',
      actionLabel: 'Mark Ready',
      btnClass: 'btn-info',
      description: 'Order is packed and ready for delivery/pickup',
    },
    allowCancel: false,
  },
  READY: {
    label: 'Ready for Dispatch',
    badgeClass: 'badge-order-ready',
    icon: <Package size={13} />,
    description: 'Order ready for dispatch / customer pickup',
    nextAction: {
      targetStatus: 'DELIVERED',
      actionLabel: 'Mark Delivered',
      btnClass: 'btn-success',
      description: 'Complete order and mark as delivered',
    },
    allowCancel: false,
  },
  DELIVERED: {
    label: 'Delivered',
    badgeClass: 'badge-order-delivered',
    icon: <CheckCircle2 size={13} />,
    description: 'Order successfully delivered and fulfilled',
    nextAction: null,
    allowCancel: false,
  },
  CANCELLED: {
    label: 'Cancelled',
    badgeClass: 'badge-order-cancelled',
    icon: <XCircle size={13} />,
    description: 'Order was cancelled and reserved stock was restored',
    nextAction: null,
    allowCancel: false,
  },
};

/** The steps of the progress tracker, in order. */
export const ORDER_LIFECYCLE_STEPS = ['PLACED', 'CONFIRMED', 'PROCESSING', 'READY', 'DELIVERED'];

/** Orders can be cancelled until baking starts. */
export const CANCELLABLE_STATUSES = ['PLACED', 'PENDING_PAYMENT', 'CONFIRMED'];
