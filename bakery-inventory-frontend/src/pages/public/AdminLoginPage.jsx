import React from 'react';
import { RoleLoginForm } from '../../components/auth/RoleLoginForm';

/**
 * AdminLoginPage Component
 * Dedicated login portal for Bakery System Administrators.
 */
export const AdminLoginPage = () => {
  return (
    <RoleLoginForm
      roleKey="admin"
      roleBadge="ADMINISTRATOR"
      title="Administrator Portal Sign In"
    />
  );
};
