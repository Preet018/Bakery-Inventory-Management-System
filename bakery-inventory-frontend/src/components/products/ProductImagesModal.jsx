import { useState } from 'react';
import { RefreshCw, X, Image as ImageIcon, AlertCircle, AlertTriangle, Upload, Trash2 } from 'lucide-react';
import { productService } from '../../services/productService';
import { getErrorMessage } from '../../utils/apiError';

/**
 * The picture gallery of a product: view, add and remove pictures.
 * `onImagesChange(productId, change)` gets a function from the old list of pictures to the new one.
 */
export const ProductImagesModal = ({ product, onClose, onImagesChange, onSuccess }) => {
  const [newImages, setNewImages] = useState([]);
  const [newImagePreviews, setNewImagePreviews] = useState([]);
  const [uploadingImages, setUploadingImages] = useState(false);
  const [imageActionError, setImageActionError] = useState(null);
  const [imageToDelete, setImageToDelete] = useState(null);
  const [deletingImage, setDeletingImage] = useState(false);

  const handleNewImagesSelected = (e) => {
    const files = Array.from(e.target.files || []);
    if (files.length === 0) return;

    setNewImages((prev) => [...prev, ...files]);
    const previews = files.map((file) => URL.createObjectURL(file));
    setNewImagePreviews((prev) => [...prev, ...previews]);
  };

  const handleRemoveNewImagePreview = (index) => {
    setNewImages((prev) => prev.filter((_, i) => i !== index));
    setNewImagePreviews((prev) => {
      URL.revokeObjectURL(prev[index]);
      return prev.filter((_, i) => i !== index);
    });
  };

  const handleUploadAdditionalImages = async () => {
    if (newImages.length === 0) return;

    setUploadingImages(true);
    setImageActionError(null);

    try {
      const uploaded = await productService.addProductImages(product.id, newImages);
      onImagesChange(product.id, (images) => [...images, ...uploaded]);

      setNewImages([]);
      setNewImagePreviews([]);
      onSuccess('Product images added successfully.');
    } catch (err) {
      console.error('Failed to upload images:', err);
      setImageActionError(
        getErrorMessage(err, 'Failed to upload images. Note: images can only be uploaded for active products.')
      );
    } finally {
      setUploadingImages(false);
    }
  };

  const handleConfirmDeleteImage = async () => {
    if (!imageToDelete) return;

    setDeletingImage(true);
    setImageActionError(null);

    try {
      await productService.removeProductImage(product.id, imageToDelete.id);
      onImagesChange(product.id, (images) => images.filter((img) => img.id !== imageToDelete.id));

      setImageToDelete(null);
      onSuccess('Product image removed.');
    } catch (err) {
      console.error('Failed to remove image:', err);
      setImageActionError(
        getErrorMessage(err, 'Failed to remove image. A product must retain at least one image.')
      );
      setImageToDelete(null);
    } finally {
      setDeletingImage(false);
    }
  };

  return (
    <>
      <div className="modal-overlay" onClick={onClose}>
        <div
          className="modal-container card backoffice-modal gallery-modal"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="modal-header">
            <div className="modal-header-icon-title">
              <div className="header-icon-box icon-purple">
                <ImageIcon size={20} className="text-purple" />
              </div>
              <div>
                <h3>Manage Images — {product.name}</h3>
                <div className="modal-subtitle">
                  View, upload additional images, or remove existing gallery images
                </div>
              </div>
            </div>
            <button
              type="button"
              className="modal-close-btn"
              onClick={onClose}
              aria-label="Close modal"
            >
              <X size={18} />
            </button>
          </div>

          <div className="modal-body-content">
            {imageActionError && (
              <div className="error-alert mb-3">
                <AlertCircle size={16} />
                <span>{imageActionError}</span>
              </div>
            )}

            {/* Current Active Gallery Images */}
            <div className="gallery-section">
              <h4 className="gallery-section-title">
                Current Gallery Images ({product.images?.length || 0})
              </h4>

              {(!product.images || product.images.length === 0) ? (
                <p className="text-muted">No images uploaded for this product.</p>
              ) : (
                <div className="gallery-grid">
                  {product.images.map((img) => (
                    <div key={img.id} className="gallery-card">
                      <img
                        src={productService.getImageUrl(img.imagePath)}
                        alt="Product"
                        className="gallery-card-img"
                      />
                      <div className="gallery-card-overlay">
                        <button
                          type="button"
                          className="btn-delete-img"
                          title={
                            product.images.length === 1
                              ? 'Cannot delete the only image of a product'
                              : 'Delete image'
                          }
                          onClick={() => {
                            if (product.images.length === 1) {
                              setImageActionError('Cannot delete the only remaining image of a product.');
                            } else {
                              setImageToDelete(img);
                            }
                          }}
                        >
                          <Trash2 size={14} />
                          <span>Remove</span>
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* Upload Additional Images Section */}
            <div className="upload-additional-section mt-4 pt-3 border-top">
              <h4 className="gallery-section-title">Add Additional Images</h4>
              <div className="image-upload-dropzone mt-2">
                <input
                  type="file"
                  id="add-images-input"
                  multiple
                  accept="image/png,image/jpeg,image/jpg,image/webp"
                  disabled={uploadingImages}
                  onChange={handleNewImagesSelected}
                  style={{ display: 'none' }}
                />
                <label
                  htmlFor="add-images-input"
                  className="upload-dropzone-label"
                >
                  <Upload size={22} className="text-primary mb-1" />
                  <span>Select new image(s) to add to gallery</span>
                  <small className="text-muted">PNG, JPG, WEBP supported</small>
                </label>
              </div>

              {/* Previews for new upload queue */}
              {newImagePreviews.length > 0 && (
                <div className="mt-3">
                  <div className="image-previews-grid mb-3">
                    {newImagePreviews.map((previewUrl, idx) => (
                      <div key={idx} className="image-preview-thumb">
                        <img src={previewUrl} alt={`New Preview ${idx + 1}`} />
                        <button
                          type="button"
                          onClick={() => handleRemoveNewImagePreview(idx)}
                          className="preview-remove-btn"
                          title="Remove preview"
                        >
                          <X size={14} />
                        </button>
                      </div>
                    ))}
                  </div>
                  <button
                    type="button"
                    onClick={handleUploadAdditionalImages}
                    className="btn-primary"
                    disabled={uploadingImages}
                  >
                    {uploadingImages ? (
                      <>
                        <RefreshCw size={15} className="spinner" />
                        <span>Uploading...</span>
                      </>
                    ) : (
                      <>
                        <Upload size={15} />
                        <span>Upload {newImages.length} Image(s)</span>
                      </>
                    )}
                  </button>
                </div>
              )}
            </div>
          </div>

          <div className="modal-actions flex-end mt-4 pt-3 border-top">
            <button
              type="button"
              className="btn-secondary"
              onClick={onClose}
            >
              Close
            </button>
          </div>
        </div>
      </div>

      {/* Delete confirmation, above the gallery */}
      {imageToDelete && (
        <div className="modal-overlay" onClick={() => !deletingImage && setImageToDelete(null)}>
          <div
            className="modal-container card confirmation-modal backoffice-modal"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="modal-header">
              <div className="modal-header-icon-title">
                <div className="header-icon-box icon-red">
                  <AlertTriangle size={20} className="text-danger" />
                </div>
                <div>
                  <h3>Delete Product Image</h3>
                  <div className="modal-subtitle">
                    Permanent removal of image #{imageToDelete.id}
                  </div>
                </div>
              </div>
              <button
                type="button"
                className="modal-close-btn"
                onClick={() => setImageToDelete(null)}
                disabled={deletingImage}
                aria-label="Close modal"
              >
                <X size={18} />
              </button>
            </div>
            <div className="confirmation-modal-body py-2">
              <p>
                Are you sure you want to permanently delete image <strong>#{imageToDelete.id}</strong> from{' '}
                <strong>"{product.name}"</strong>?
              </p>
              <p className="text-muted text-sm mt-1">This operation cannot be undone.</p>
            </div>
            <div className="modal-actions flex-end gap-2 mt-4 pt-3 border-top">
              <button
                type="button"
                className="btn-secondary"
                onClick={() => setImageToDelete(null)}
                disabled={deletingImage}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn-danger"
                onClick={handleConfirmDeleteImage}
                disabled={deletingImage}
              >
                {deletingImage ? (
                  <>
                    <RefreshCw size={15} className="spinner" />
                    <span>Deleting...</span>
                  </>
                ) : (
                  <>
                    <Trash2 size={15} />
                    <span>Confirm Delete</span>
                  </>
                )}
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
};
