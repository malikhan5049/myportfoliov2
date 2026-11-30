import React, { useEffect, useState } from 'react';
import { Button, Modal } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { createEntity } from 'app/entities/app-card/app-card.reducer';
import type { IAppCard } from 'app/shared/model/app-card.model';
import { Authority } from 'app/shared/jhipster/constants';
import { getUsers } from 'app/shared/reducers/user-management';
import { convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { ADD_NEW_CLASSIFICATION, collectClassifications, userDisplayName } from './admin-app-form.utils';
import { COVER_ACCEPT_ATTRIBUTE, adminCoverErrorKey, readCoverAsDataUrl, validateCoverFile } from './cover-upload';
import type { CoverValidationError } from './cover-upload';

export interface AdminAppFormProps {
  onClose: () => void;
  onCreated: () => void;
}

const ABSOLUTE_URL = /^[a-z][a-z0-9+.-]*:\/\/\S+$/i;

/** A card created here always points at a running absolute app URL, never at an MFE route. */
const isAbsoluteUrl = (value: unknown): boolean => {
  if (typeof value !== 'string') {
    return false;
  }
  const candidate = value.trim();
  if (!ABSOLUTE_URL.test(candidate)) {
    return false;
  }
  try {
    const parsed = new URL(candidate);
    return parsed.protocol.length > 0;
  } catch {
    return false;
  }
};

/** `menuLinks` is stored as the JSON string the federated menu loader consumes. */
const isMenuLinksJson = (value: unknown): boolean => {
  if (typeof value !== 'string' || value.trim() === '') {
    return true;
  }
  try {
    const parsed = JSON.parse(value.trim());
    return typeof parsed === 'object' && parsed !== null;
  } catch {
    return false;
  }
};

const toCount = (value: unknown): number => {
  const parsed = Number(value);
  return Number.isInteger(parsed) && parsed >= 0 ? parsed : 0;
};

/** Counters are stored as non-negative integers; anything else is rejected before submitting. */
const isWholeNumber = (value: unknown): boolean => {
  if (typeof value === 'number') {
    return Number.isInteger(value) && value >= 0;
  }
  if (typeof value !== 'string') {
    return false;
  }
  const candidate = value.trim();
  return /^\d+$/.test(candidate);
};

const wholeNumberMessage = (value: unknown): string => {
  // A negative value is always the "too small" case, whole number or not. Matching a leading minus
  // first keeps `-1.5` from being reported as a malformed integer.
  const isNegative = typeof value === 'number' ? value < 0 : typeof value === 'string' && /^-/.test(value.trim());
  if (isNegative) {
    return translate('landing.admin.errors.negative');
  }
  return translate('landing.admin.errors.number');
};

const buildDefaultValues = () => ({
  title: '',
  description: '',
  classification: '',
  targetUrl: '',
  menuLinks: '',
  tags: '',
  developerName: '',
  setupMinutes: '',
  addedDate: displayDefaultDateTime(),
  upvotes: 0,
  downvotes: 0,
  commentCount: 0,
  impressions: 0,
});

const requiredRule = () => ({ value: true, message: translate('landing.admin.errors.required') });

const wholeNumberRule = () => ({
  required: requiredRule(),
  validate: (value: unknown) => isWholeNumber(value) || wholeNumberMessage(value),
});

export const AdminAppForm = ({ onClose, onCreated }: AdminAppFormProps) => {
  const dispatch = useAppDispatch();
  const account = useAppSelector(state => state.authentication.account);
  const errorMessage = useAppSelector(state => state.gateway.appCard.errorMessage);
  const cards = useAppSelector(state => state.gateway.appCard.entities ?? []);
  const users = useAppSelector(state => state.userManagement.users ?? []);
  const classifications = collectClassifications(cards);
  const isAdmin = account?.authorities?.includes(Authority.ADMIN) ?? false;
  // Freeze the starting values: ValidatedForm resets whenever the defaultValues identity changes.
  const [defaultValues] = useState(buildDefaultValues);
  const [createFailed, setCreateFailed] = useState(false);
  const [addingClassification, setAddingClassification] = useState(false);
  const [coverFile, setCoverFile] = useState<File | null>(null);
  const [coverError, setCoverError] = useState<CoverValidationError | null>(null);
  const [coverReadFailed, setCoverReadFailed] = useState(false);

  useEffect(() => {
    if (isAdmin) {
      void dispatch(getUsers({}));
    }
  }, [dispatch, isAdmin]);

  if (!isAdmin) {
    return null;
  }

  const onCoverChange = (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0] ?? null;
    setCoverReadFailed(false);
    if (!file) {
      setCoverFile(null);
      setCoverError(null);
    } else {
      const error = validateCoverFile(file);
      setCoverError(error);
      setCoverFile(error ? null : file);
    }
    // Clearing the input lets the admin pick the same file again after a rejection.
    event.target.value = '';
  };

  const saveEntity = async (values: Record<string, any>) => {
    // An invalid cover must block creation: without this the card would be saved without a cover
    // while the validation error is still on screen.
    if (coverError) {
      return;
    }

    const menuLinks = values.menuLinks?.trim();
    const setupMinutes = values.setupMinutes?.toString().trim();
    const classification =
      values.classification === ADD_NEW_CLASSIFICATION ? values.classificationCustom?.trim() : values.classification?.trim();

    const entity: IAppCard = {
      title: values.title?.trim(),
      description: values.description?.trim(),
      classification,
      targetUrl: values.targetUrl?.trim(),
      // Cards published from the catalog always link to an external, absolute URL.
      internal: false,
      menuLinks: menuLinks ? menuLinks : null,
      tags: values.tags?.trim() || null,
      developerName: values.developerName?.trim() || null,
      setupMinutes: setupMinutes ? Number(setupMinutes) : null,
      addedDate: convertDateTimeToServer(values.addedDate),
      upvotes: toCount(values.upvotes),
      downvotes: toCount(values.downvotes),
      commentCount: toCount(values.commentCount),
      impressions: toCount(values.impressions),
    };

    // The cover is optional: only a successfully read file adds the key to the payload.
    if (coverFile && !coverError) {
      try {
        entity.coverImageUrl = await readCoverAsDataUrl(coverFile);
      } catch {
        setCoverReadFailed(true);
        return;
      }
    }

    setCreateFailed(false);
    const result = await dispatch(createEntity(entity));
    if (createEntity.fulfilled.match(result)) {
      onCreated();
    } else if (createEntity.rejected.match(result)) {
      // The generated slice stores the serialized server error; the dialog stays open so the
      // admin can correct the fields and retry.
      setCreateFailed(true);
    }
  };

  return (
    <Modal show onHide={onClose} centered aria-labelledby="landing-admin-dialog-title" data-cy="adminAppForm">
      <Modal.Header closeButton>
        <Modal.Title id="landing-admin-dialog-title">{translate('landing.admin.title')}</Modal.Title>
      </Modal.Header>
      <Modal.Body>
        {createFailed ? (
          <div className="alert alert-danger" role="alert" data-cy="adminAppError">
            {translate('landing.admin.errors.createFailed')}
            {errorMessage ? ` ${errorMessage}` : null}
          </div>
        ) : null}
        {/* ValidatedForm only registers its direct children, so every field sits at this level. */}
        <ValidatedForm mode="all" defaultValues={defaultValues} onSubmit={saveEntity}>
          <p className="text-muted">{translate('landing.admin.subtitle')}</p>

          <ValidatedField
            label={translate('landing.admin.fields.title')}
            id="landing-admin-title"
            name="title"
            data-cy="adminAppTitle"
            type="text"
            validate={{ required: requiredRule() }}
          />
          <ValidatedField
            label={translate('landing.admin.fields.description')}
            id="landing-admin-description"
            name="description"
            data-cy="adminAppDescription"
            type="text"
            validate={{
              required: requiredRule(),
              maxLength: { value: 280, message: translate('landing.admin.errors.maxLength', { max: 280 }) },
            }}
          />
          <label htmlFor="landing-admin-cover" className="form-label">
            {translate('landing.admin.fields.coverImage')}
          </label>
          <input
            id="landing-admin-cover"
            type="file"
            accept={COVER_ACCEPT_ATTRIBUTE}
            data-cy="adminAppCover"
            className="form-control"
            onChange={onCoverChange}
          />
          {coverError || coverReadFailed ? (
            <p className="text-danger small" role="alert">
              {translate(coverError ? adminCoverErrorKey(coverError) : 'landing.admin.errors.coverUploadError')}
            </p>
          ) : null}
          <ValidatedField
            label={translate('landing.admin.fields.classification')}
            id="landing-admin-classification"
            name="classification"
            data-cy="adminAppClassification"
            inputTag="select"
            onChange={(event: React.ChangeEvent<HTMLSelectElement>) =>
              setAddingClassification(event.target.value === ADD_NEW_CLASSIFICATION)
            }
            validate={{ required: requiredRule() }}
          >
            <option key="select" value="">
              {translate('landing.admin.fields.classificationSelect')}
            </option>
            {classifications.map(classification => (
              <option key={classification} value={classification}>
                {classification}
              </option>
            ))}
            <option key="add-new" value={ADD_NEW_CLASSIFICATION}>
              {translate('landing.admin.fields.classificationAddNew')}
            </option>
          </ValidatedField>
          {addingClassification ? (
            <ValidatedField
              label={translate('landing.admin.fields.classificationCustom')}
              id="landing-admin-classification-custom"
              name="classificationCustom"
              data-cy="adminAppClassificationCustom"
              type="text"
              validate={{ required: requiredRule() }}
            />
          ) : null}
          <ValidatedField
            label={translate('landing.admin.fields.targetUrl')}
            id="landing-admin-target-url"
            name="targetUrl"
            data-cy="adminAppTargetUrl"
            type="text"
            placeholder="https://example.com"
            validate={{
              required: requiredRule(),
              validate: (value: unknown) => isAbsoluteUrl(value) || translate('landing.admin.errors.targetUrl'),
            }}
          />
          <ValidatedField
            label={translate('landing.admin.fields.menuLinks')}
            id="landing-admin-menu-links"
            name="menuLinks"
            data-cy="adminAppMenuLinks"
            inputTag="textarea"
            placeholder={translate('landing.admin.fields.menuLinksPlaceholder')}
            validate={{
              validate: (value: unknown) => isMenuLinksJson(value) || translate('landing.admin.errors.menuLinks'),
            }}
          />
          <ValidatedField
            label={translate('landing.admin.fields.tags')}
            id="landing-admin-tags"
            name="tags"
            data-cy="adminAppTags"
            type="text"
            placeholder={translate('landing.admin.fields.tagsPlaceholder')}
          />
          <ValidatedField
            label={translate('landing.admin.fields.developerName')}
            id="landing-admin-developer-name"
            name="developerName"
            data-cy="adminAppDeveloperName"
            inputTag="select"
          >
            <option key="none" value="">
              {translate('landing.admin.fields.developerNone')}
            </option>
            {users.map(user => (
              <option key={user.login} value={user.login}>
                {userDisplayName(user)}
              </option>
            ))}
          </ValidatedField>
          <ValidatedField
            label={translate('landing.admin.fields.setupMinutes')}
            id="landing-admin-setup-minutes"
            name="setupMinutes"
            data-cy="adminAppSetupMinutes"
            type="text"
            validate={{
              validate: (value: unknown) => !value || isWholeNumber(value) || wholeNumberMessage(value),
            }}
          />
          <ValidatedField
            label={translate('landing.admin.fields.addedDate')}
            id="landing-admin-added-date"
            name="addedDate"
            data-cy="adminAppAddedDate"
            type="datetime-local"
            validate={{ required: requiredRule() }}
          />
          <ValidatedField
            label={translate('landing.admin.fields.upvotes')}
            id="landing-admin-upvotes"
            name="upvotes"
            data-cy="adminAppUpvotes"
            type="text"
            validate={wholeNumberRule()}
          />
          <ValidatedField
            label={translate('landing.admin.fields.downvotes')}
            id="landing-admin-downvotes"
            name="downvotes"
            data-cy="adminAppDownvotes"
            type="text"
            validate={wholeNumberRule()}
          />
          <ValidatedField
            label={translate('landing.admin.fields.commentCount')}
            id="landing-admin-comment-count"
            name="commentCount"
            data-cy="adminAppCommentCount"
            type="text"
            validate={wholeNumberRule()}
          />
          <ValidatedField
            label={translate('landing.admin.fields.impressions')}
            id="landing-admin-impressions"
            name="impressions"
            data-cy="adminAppImpressions"
            type="text"
            validate={wholeNumberRule()}
          />

          <div className="d-flex justify-content-end gap-2 mt-3">
            <Button variant="secondary" type="button" onClick={onClose} data-cy="adminAppCancel">
              <FontAwesomeIcon icon="ban" aria-hidden="true" />
              &nbsp;
              <Translate contentKey="landing.admin.cancel">Cancel</Translate>
            </Button>
            <Button variant="primary" type="submit" data-cy="adminAppSubmit">
              <FontAwesomeIcon icon="save" aria-hidden="true" />
              &nbsp;
              <Translate contentKey="landing.admin.submit">Create service</Translate>
            </Button>
          </div>
        </ValidatedForm>
      </Modal.Body>
    </Modal>
  );
};

export default AdminAppForm;
