import { useState } from 'react';
import { Plus, RefreshCw, X, Edit2, AlertCircle, Upload, Tag } from 'lucide-react';
import { CustomSelect } from '../common/CustomSelect';
import { productService } from '../../services/productService';
import { getErrorMessage, getFieldErrors } from '../../utils/apiError';

const initialForm = (product, categories, suppliers) => {
  if (product) {
    return {
      name: product.name || '',
      description: product.description || '',
      price: product.price ? String(product.price) : '',
      categoryId: product.categoryId ? String(product.categoryId) : '',
      supplierId: product.supplierId ? String(product.supplierId) : '',
    };
  }
  return {
    name: '',
    description: '',
    price: '',
    categoryId: categories.length > 0 ? String(categories[0].id) : '',
    supplierId: suppliers.length > 0 ? String(suppliers[0].id) : '',
  };
};

/**
 * The product form: creates a product with its first pictures, or edits the details of `product`.
 * Pictures of an existing product are handled by ProductImagesModal.
 */
export const ProductFormModal = ({ product, categories, suppliers, onClose, onSaved }) => {
  const isEdit = Boolean(product);
  const idPrefix = isEdit ? 'edit-product' : 'create-product';

  const [formData, setFormData] = useState(() => initialForm(product, categories, suppliers));
  const [createImages, setCreateImages] = useState([]);
  const [createImagePreviews, setCreateImagePreviews] = useState([]);
  const [formErrors, setFormErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [modalError, setModalError] = useState(null);

  const handleCreateImageChange = (e) => {
    const files = Array.from(e.target.files || []);
    if (files.length === 0) return;

    setCreateImages((prev) => [...prev, ...files]);

    // Create object URLs for preview
    const newPreviews = files.map((file) => URL.createObjectURL(file));
    setCreateImagePreviews((prev) => [...prev, ...newPreviews]);
  };

  const handleRemoveCreateImage = (index) => {
    setCreateImages((prev) => prev.filter((_, i) => i !== index));
    setCreateImagePreviews((prev) => {
      URL.revokeObjectURL(prev[index]);
      return prev.filter((_, i) => i !== index);
    });
  };

  const validateForm = () => {
    const errors = {};
    if (!formData.name?.trim()) {
      errors.name = 'Product name is required';
    } else if (formData.name.trim().length > 150) {
      errors.name = 'Product name must not exceed 150 characters';
    }

    if (formData.description && formData.description.length > 2000) {
      errors.description = 'Description must not exceed 2000 characters';
    }

    if (!formData.price || isNaN(Number(formData.price)) || Number(formData.price) <= 0) {
      errors.price = 'Price must be greater than zero';
    }

    if (!formData.categoryId) {
      errors.categoryId = 'Please select a category';
    }

    if (!formData.supplierId) {
      errors.supplierId = 'Please select a supplier';
    }

    if (!isEdit && createImages.length === 0) {
      errors.images = 'At least one product image is required';
    }

    setFormErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!validateForm()) return;

    setSubmitting(true);
    setModalError(null);

    try {
      const payload = {
        name: formData.name.trim(),
        description: formData.description?.trim() || null,
        price: parseFloat(formData.price),
        categoryId: parseInt(formData.categoryId, 10),
        supplierId: parseInt(formData.supplierId, 10),
      };

      onSaved(
        isEdit
          ? await productService.updateProduct(product.id, payload)
          : await productService.createProduct(payload, createImages)
      );
    } catch (err) {
      console.error(isEdit ? 'Update product failed:' : 'Create product failed:', err);
      setModalError(
        getErrorMessage(
          err,
          isEdit
            ? 'Failed to update product. Please check form values.'
            : 'Failed to create product. Please verify inputs.'
        )
      );
      const fields = getFieldErrors(err);
      if (fields && Object.keys(fields).length > 0) {
        setFormErrors((prev) => ({ ...prev, ...fields }));
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={() => !submitting && onClose()}>
      <div
        className="modal-container card backoffice-modal product-form-modal"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-header">
          <div className="modal-header-icon-title">
            <div className="header-icon-box icon-amber">
              {isEdit ? <Edit2 size={20} className="text-primary" /> : <Tag size={20} className="text-primary" />}
            </div>
            <div>
              <h3>{isEdit ? `Edit Product #${product.id}` : 'Create New Product'}</h3>
              <div className="modal-subtitle">
                {isEdit
                    ? 'Update catalog details, pricing, category, and supplier'
                    : 'Add a new product to the bakery catalog with pricing, category, and images'}
              </div>
            </div>
          </div>
          <button
            type="button"
            className="modal-close-btn"
            onClick={onClose}
            disabled={submitting}
            aria-label="Close modal"
          >
            <X size={18} />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="modal-form">
          <div className="modal-body-content">
            {modalError && (
              <div className="error-alert mb-3">
                <AlertCircle size={16} />
                <span>{modalError}</span>
              </div>
            )}

            {/* Product Name */}
            <div className="form-group mb-3">
              <label className="form-label" htmlFor={`${idPrefix}-name`}>
                Product Name <span className="text-danger">*</span>
              </label>
              <input
                type="text"
                id={`${idPrefix}-name`}
                className={`form-input ${formErrors.name ? 'input-error' : ''}`}
                placeholder={isEdit ? undefined : 'e.g. Sourdough Loaf'}
                maxLength={150}
                value={formData.name}
                onChange={(e) => setFormData({ ...formData, name: e.target.value })}
              />
              {formErrors.name && (
                <span className="field-error-text">{formErrors.name}</span>
              )}
            </div>

            {/* 2-Column Grid: Price, Category */}
            <div className="modal-form-grid-2">
              {/* Price */}
              <div className="form-group mb-3">
                <label className="form-label" htmlFor={`${idPrefix}-price`}>
                  Price (₹) <span className="text-danger">*</span>
                </label>
                <input
                  type="number"
                  id={`${idPrefix}-price`}
                  step="0.01"
                  min="0.01"
                  className={`form-input ${formErrors.price ? 'input-error' : ''}`}
                  placeholder={isEdit ? undefined : '0.00'}
                  value={formData.price}
                  onChange={(e) => setFormData({ ...formData, price: e.target.value })}
                />
                {formErrors.price && (
                  <span className="field-error-text">{formErrors.price}</span>
                )}
              </div>

              {/* Category */}
              <div className="form-group mb-3">
                <label className="form-label" htmlFor={`${idPrefix}-category`}>
                  Category <span className="text-danger">*</span>
                </label>
                <CustomSelect
                  id={`${idPrefix}-category`}
                  className={`modal-custom-select ${formErrors.categoryId ? 'input-error' : ''}`}
                  options={[
                    { value: '', label: 'Select Category' },
                    ...categories.map((c) => ({ value: c.id, label: c.name }))
                  ]}
                  value={formData.categoryId}
                  onChange={(val) => setFormData({ ...formData, categoryId: val })}
                  placeholder="Select Category"
                />
                {formErrors.categoryId && (
                  <span className="field-error-text">{formErrors.categoryId}</span>
                )}
              </div>
            </div>

            {/* Supplier */}
            <div className="form-group mb-3">
              <label className="form-label" htmlFor={`${idPrefix}-supplier`}>
                Supplier <span className="text-danger">*</span>
              </label>
              <CustomSelect
                id={`${idPrefix}-supplier`}
                className={`modal-custom-select ${formErrors.supplierId ? 'input-error' : ''}`}
                options={[
                  { value: '', label: 'Select Supplier' },
                  ...suppliers.map((s) => ({ value: s.id, label: `${s.name}${!s.isActive ? ' (Inactive)' : ''}` }))
                ]}
                value={formData.supplierId}
                onChange={(val) => setFormData({ ...formData, supplierId: val })}
                placeholder="Select Supplier"
              />
              {formErrors.supplierId && (
                <span className="field-error-text">{formErrors.supplierId}</span>
              )}
            </div>

            {/* Description */}
            <div className="form-group mb-3">
              <label className="form-label" htmlFor={`${idPrefix}-desc`}>
                Description <span className="text-muted">(Optional, max 2000 chars)</span>
              </label>
              <textarea
                id={`${idPrefix}-desc`}
                rows={3}
                className={`form-input ${formErrors.description ? 'input-error' : ''}`}
                placeholder={isEdit ? undefined : 'Artisan loaf made with 24-hour slow fermentation...'}
                maxLength={2000}
                value={formData.description}
                onChange={(e) => setFormData({ ...formData, description: e.target.value })}
              />
              {formErrors.description && (
                <span className="field-error-text">{formErrors.description}</span>
              )}
            </div>

            {/* Product Images Upload, when creating */}
            {!isEdit && (
              <div className="form-group mb-2">
                <label className="form-label">
                  Product Images <span className="text-danger">* (At least 1 required)</span>
                </label>
                <div className="image-upload-dropzone">
                  <input
                    type="file"
                    id="create-images-input"
                    multiple
                    accept="image/png,image/jpeg,image/jpg,image/webp"
                    onChange={handleCreateImageChange}
                    style={{ display: 'none' }}
                  />
                  <label htmlFor="create-images-input" className="upload-dropzone-label">
                    <Upload size={24} className="text-primary mb-1" />
                    <span>Click to upload product image(s)</span>
                    <small className="text-muted">PNG, JPG, WEBP formats supported</small>
                  </label>
                </div>
                {formErrors.images && (
                  <span className="field-error-text">{formErrors.images}</span>
                )}

                {/* Previews */}
                {createImagePreviews.length > 0 && (
                  <div className="image-previews-grid mt-2">
                    {createImagePreviews.map((previewUrl, idx) => (
                      <div key={idx} className="image-preview-thumb">
                        <img src={previewUrl} alt={`Preview ${idx + 1}`} />
                        <button
                          type="button"
                          onClick={() => handleRemoveCreateImage(idx)}
                          className="preview-remove-btn"
                          title="Remove image"
                        >
                          <X size={14} />
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
          </div>

          <div className="modal-actions flex-end gap-2 mt-4 pt-3 border-top">
            <button
              type="button"
              className="btn-secondary"
              onClick={onClose}
              disabled={submitting}
            >
              Cancel
            </button>
            <button
              type="submit"
              className="btn-primary"
              disabled={submitting}
            >
              {submitting ? (
                <>
                  <RefreshCw size={16} className="spinner" />
                  <span>{isEdit ? 'Saving...' : 'Creating...'}</span>
                </>
              ) : isEdit ? (
                <span>Save Changes</span>
              ) : (
                <>
                  <Plus size={16} />
                  <span>Create Product</span>
                </>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
