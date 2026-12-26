import React from 'react';
import { RoleLoginForm } from '../../components/auth/RoleLoginForm';

/**
 * CustomerLoginPage Component
 * Dedicated login portal for Bakery Customers.
 */
export const CustomerLoginPage = () => {
  return (
    <RoleLoginForm
      roleKey="customer"
      roleBadge="CUSTOMER"
      title="Customer Portal Sign In"
    />
  );
};
