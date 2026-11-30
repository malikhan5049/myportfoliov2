import React, { useId, useState } from 'react';
import { translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import { Modal, Offcanvas } from 'react-bootstrap';
import { toast } from 'react-toastify';

import type { EngagementState } from './engagement';

export interface CardBookmarkProps {
  engagement: EngagementState;
}

/**
 * Bookmark toggle for the card header. The state lives in the engagement overlay, so the toggle survives
 * a remount and the widget rail (Task 10) can read the same persisted set later.
 */
export function CardBookmark({ engagement }: CardBookmarkProps) {
  const label = translate(engagement.bookmarked ? 'landing.engagement.removeBookmark' : 'landing.engagement.bookmark');

  return (
    <button
      type="button"
      className={`btn btn-sm btn-link p-0 text-decoration-none card-bookmark-button${
        engagement.bookmarked ? ' text-warning' : ' text-body-secondary'
      }`}
      aria-pressed={engagement.bookmarked}
      aria-label={label}
      title={label}
      onClick={engagement.toggleBookmark}
      data-cy="appCard-bookmark"
    >
      <FontAwesomeIcon icon="bookmark" aria-hidden="true" />
    </button>
  );
}

export interface CardFooterProps {
  engagement: EngagementState;
}

const actionClass = (active: boolean) =>
  `btn btn-sm btn-link p-0 d-inline-flex align-items-center gap-1 text-decoration-none ${
    active ? 'text-primary fw-semibold' : 'text-body-secondary'
  }`;

/**
 * Footer with the five engagement affordances of the reference cards: upvote, comments, downvote,
 * copy-link and views.
 *
 * Everything renders from `EngagementState`, so counts move optimistically and the footer owns only the
 * transient UI (the comments drawer draft and the views explainer modal). Styling uses Bootstrap utility
 * classes and theme variables only, which keeps light and dark themes identical (R28).
 */
export function CardFooter({ engagement }: CardFooterProps) {
  const [explainerOpen, setExplainerOpen] = useState(false);
  const [commentsOpen, setCommentsOpen] = useState(false);
  const [commentDraft, setCommentDraft] = useState('');
  const explainerTitleId = useId();
  const commentsTitleId = useId();
  const commentsDrawerId = useId();

  const handleCopyLink = () => {
    const announce = (copied: boolean) => {
      if (copied) {
        toast.success(translate('landing.engagement.copied'));
        return;
      }
      // Clipboard permission denied or an insecure context: say so instead of claiming a copy.
      toast.error(translate('landing.engagement.copyFailed'));
    };

    engagement.copyLink().then(announce, () => announce(false));
  };

  const handleImpressions = () => {
    engagement.explainImpressions();
    setExplainerOpen(true);
  };

  const handleSubmitComment = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const text = commentDraft.trim();
    if (!text) {
      return;
    }
    engagement.addComment(text);
    setCommentDraft('');
  };

  return (
    <div className="engagement-footer d-flex align-items-center gap-3" data-cy="appCard-engagement">
      <button
        type="button"
        className={actionClass(engagement.vote === 'up')}
        aria-pressed={engagement.vote === 'up'}
        aria-label={translate('landing.engagement.upvote')}
        title={translate('landing.engagement.upvote')}
        onClick={engagement.toggleUp}
        data-cy="appCard-upvote"
      >
        <FontAwesomeIcon icon="thumbs-up" aria-hidden="true" />
        <span data-cy="appCard-upvoteCount">{engagement.upvotes}</span>
      </button>

      <button
        type="button"
        className={actionClass(commentsOpen)}
        aria-label={translate('landing.engagement.comments')}
        title={translate('landing.engagement.comments')}
        aria-expanded={commentsOpen}
        aria-haspopup="dialog"
        aria-controls={commentsDrawerId}
        onClick={() => setCommentsOpen(true)}
        data-cy="appCard-commentsToggle"
      >
        <FontAwesomeIcon icon="comment" aria-hidden="true" />
        <span data-cy="appCard-commentCount">{engagement.commentCount}</span>
      </button>

      <button
        type="button"
        className={actionClass(engagement.vote === 'down')}
        aria-pressed={engagement.vote === 'down'}
        aria-label={translate('landing.engagement.downvote')}
        title={translate('landing.engagement.downvote')}
        onClick={engagement.toggleDown}
        data-cy="appCard-downvote"
      >
        <FontAwesomeIcon icon="thumbs-down" aria-hidden="true" />
        <span data-cy="appCard-downvoteCount">{engagement.downvotes}</span>
      </button>

      <button
        type="button"
        className={actionClass(false)}
        aria-label={translate('landing.engagement.share')}
        title={translate('landing.engagement.share')}
        onClick={handleCopyLink}
        data-cy="appCard-copyLink"
      >
        <FontAwesomeIcon icon="link" aria-hidden="true" />
      </button>

      <button
        type="button"
        className={actionClass(explainerOpen)}
        aria-label={translate('landing.engagement.impressions')}
        title={translate('landing.engagement.impressions')}
        onClick={handleImpressions}
        data-cy="appCard-impressions"
      >
        <FontAwesomeIcon icon="chart-column" aria-hidden="true" />
        <span data-cy="appCard-impressionCount">{engagement.impressions}</span>
      </button>

      <Offcanvas
        id={commentsDrawerId}
        show={commentsOpen}
        onHide={() => setCommentsOpen(false)}
        placement="end"
        aria-labelledby={commentsTitleId}
        data-cy="appCard-commentsDrawer"
      >
        <Offcanvas.Header closeButton closeLabel={translate('landing.engagement.close')}>
          <Offcanvas.Title id={commentsTitleId}>{translate('landing.engagement.commentsTitle')}</Offcanvas.Title>
        </Offcanvas.Header>
        <Offcanvas.Body>
          {engagement.comments.length === 0 ? (
            <p className="text-body-secondary" data-cy="appCard-commentsEmpty">
              {translate('landing.engagement.commentsEmpty')}
            </p>
          ) : (
            <ul className="list-unstyled d-flex flex-column gap-2" aria-label={translate('landing.engagement.comments')}>
              {engagement.comments.map((comment, index) => (
                <li key={`${index}-${comment}`} className="border rounded p-2" data-cy="appCard-comment">
                  {comment}
                </li>
              ))}
            </ul>
          )}
          <form className="d-flex gap-2 mt-3" onSubmit={handleSubmitComment}>
            <input
              type="text"
              className="form-control form-control-sm"
              value={commentDraft}
              aria-label={translate('landing.engagement.commentPlaceholder')}
              placeholder={translate('landing.engagement.commentPlaceholder')}
              onChange={event => setCommentDraft(event.target.value)}
              data-cy="appCard-commentInput"
            />
            <button type="submit" className="btn btn-sm btn-primary text-nowrap" data-cy="appCard-commentSubmit">
              {translate('landing.engagement.addComment')}
            </button>
          </form>
        </Offcanvas.Body>
      </Offcanvas>

      <Modal
        show={explainerOpen}
        onHide={() => setExplainerOpen(false)}
        centered
        animation={false}
        aria-labelledby={explainerTitleId}
        data-cy="appCard-impressionsExplainer"
      >
        <Modal.Header closeButton closeLabel={translate('landing.engagement.close')}>
          <Modal.Title id={explainerTitleId}>{translate('landing.engagement.explainerTitle')}</Modal.Title>
        </Modal.Header>
        <Modal.Body>{translate('landing.engagement.explainerBody')}</Modal.Body>
      </Modal>
    </div>
  );
}

export default CardFooter;
