import { useState } from 'react';
import {
  Package,
  Edit2,
  Image as ImageIcon,
  CheckCircle2,
  XCircle,
  Clock,
  Layers,
  Truck,
  ChevronLeft,
  ChevronRight,
} from 'lucide-react';
import { productService } from '../../services/productService';

/** One product in the admin product list, with its pictures and actions. */
export const AdminProductCard = ({
  product,
  categoriesMap,
  suppliersMap,
  onEdit,
  onManageImages,
  onToggleStatus,
}) => {
  const images = product.images || [];
  const imageCount = images.length;
  const [activeImageIndex, setActiveImageIndex] = useState(0);

  // Safe current image
  const currentImage = images[activeImageIndex] || images[0];

  const handlePrevImage = (e) => {
    e.stopPropagation();
    setActiveImageIndex((prev) => (prev > 0 ? prev - 1 : imageCount - 1));
  };

  const handleNextImage = (e) => {
    e.stopPropagation();
    setActiveImageIndex((prev) => (prev < imageCount - 1 ? prev + 1 : 0));
  };

  const categoryName = categoriesMap[product.categoryId] || '—';
  const supplierName = suppliersMap[product.supplierId] || '—';

  return (
    <div
      className={`product-directory-card card ${!product.isActive ? 'product-card-inactive' : ''}`}
    >
      {/* Left Section: Product Image Area */}
      <div className="product-card-media">
        {currentImage ? (
          <img
            key={currentImage.id || currentImage.imagePath || activeImageIndex}
            src={productService.getImageUrl(currentImage.imagePath)}
            alt={product.name}
            className="product-card-img"
            onError={(e) => {
              e.target.style.display = 'none';
              if (e.target.nextSibling) {
                e.target.nextSibling.style.display = 'flex';
              }
            }}
          />
        ) : null}
        <div
          className="product-card-img-fallback"
          style={{ display: currentImage ? 'none' : 'flex' }}
        >
          <Package size={36} />
          <span>No Image</span>
        </div>

        {/* Previous & Next Navigation Arrows (only if multiple images exist) */}
        {imageCount > 1 && (
          <>
            <button
              type="button"
              onClick={handlePrevImage}
              className="gallery-nav-btn prev-btn"
              style={{ width: '28px', height: '28px', left: '6px' }}
              aria-label="Previous image"
              title="Previous image"
            >
              <ChevronLeft size={16} />
            </button>

            <button
              type="button"
              onClick={handleNextImage}
              className="gallery-nav-btn next-btn"
              style={{ width: '28px', height: '28px', right: '6px' }}
              aria-label="Next image"
              title="Next image"
            >
              <ChevronRight size={16} />
            </button>
          </>
        )}

        {/* Image Edit/Manage Button in top-right corner of image */}
        <button
          type="button"
          onClick={() => onManageImages(product)}
          className="product-img-manage-btn"
          title={`Manage Images (${imageCount})`}
          aria-label="Manage product images"
        >
          <ImageIcon size={13} />
          <span>{imageCount > 1 ? `${activeImageIndex + 1}/${imageCount}` : imageCount}</span>
        </button>
      </div>

      {/* Right Section: Product Details */}
      <div className="product-card-content">
        {/* Header Row: Title, ID, and Status Badge */}
        <div className="product-card-header">
          <div className="product-title-group">
            <span className="product-card-id">#{product.id}</span>
            <h3 className="product-card-title">{product.name}</h3>
          </div>

          {product.isActive ? (
            <span className="status-badge badge-delivered">
              <CheckCircle2 size={12} /> Active
            </span>
          ) : (
            <span className="status-badge badge-cancelled">
              <Clock size={12} /> Inactive
            </span>
          )}
        </div>

        {/* Metadata Badges: Category, Supplier, Price */}
        <div className="product-meta-row">
          <div className="product-meta-item">
            <Layers size={14} className="meta-icon" />
            <span className="meta-label">Category:</span>
            <span className="meta-value">{categoryName}</span>
          </div>

          <div className="product-meta-item">
            <Truck size={14} className="meta-icon" />
            <span className="meta-label">Supplier:</span>
            <span className="meta-value">{supplierName}</span>
          </div>

          <div className="product-meta-item product-meta-price">
            <span className="meta-label">Price:</span>
            <span className="price-tag">₹{Number(product.price || 0).toFixed(2)}</span>
          </div>
        </div>

        {/* Description */}
        <div className="product-card-description">
          {product.description ? (
            <p>{product.description}</p>
          ) : (
            <p className="no-description-text">No description provided for this product.</p>
          )}
        </div>

        {/* Bottom Action Buttons */}
        <div className="product-card-actions">
          <button
            onClick={() => onEdit(product)}
            className="btn-secondary btn-sm edit-action-btn"
            title="Edit Product Details"
          >
            <Edit2 size={14} />
            <span>Edit Details</span>
          </button>

          <button
            onClick={() => onToggleStatus(product)}
            className={`btn-sm ${
              product.isActive ? 'btn-status-deactivate' : 'btn-status-reactivate'
            }`}
            title={
              product.isActive
                ? 'Deactivate product'
                : 'Reactivate product'
            }
          >
            {product.isActive ? (
              <>
                <XCircle size={14} />
                <span>Deactivate</span>
              </>
            ) : (
              <>
                <CheckCircle2 size={14} />
                <span>Reactivate</span>
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  );
};
