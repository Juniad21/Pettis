// Small pop-up window.
// Feature: Shared building blocks.
import Modal from '@/components/ui/Modal';

/** A Modal that is open for as long as it is on the page. */
export default function Dialog({ title, icon, onClose, children, wide = false }) {
  return (
    <Modal open title={title} icon={icon} onClose={onClose} size={wide ? 'max-w-2xl' : 'max-w-lg'}>
      {children}
    </Modal>
  );
}
