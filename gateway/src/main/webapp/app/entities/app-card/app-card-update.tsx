import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, isNumber, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './app-card.reducer';

export const AppCardUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const appCardEntity = useAppSelector(state => state.gateway.appCard.entity);
  const loading = useAppSelector(state => state.gateway.appCard.loading);
  const updating = useAppSelector(state => state.gateway.appCard.updating);
  const updateSuccess = useAppSelector(state => state.gateway.appCard.updateSuccess);

  const handleClose = () => {
    navigate(`/app-card${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }
  }, []);

  useEffect(() => {
    if (updateSuccess) {
      handleClose();
    }
  }, [updateSuccess]);

  const saveEntity = values => {
    if (values.id !== undefined && typeof values.id !== 'number') {
      values.id = Number(values.id);
    }
    values.addedDate = convertDateTimeToServer(values.addedDate);
    if (values.setupMinutes !== undefined && typeof values.setupMinutes !== 'number') {
      values.setupMinutes = Number(values.setupMinutes);
    }
    if (values.upvotes !== undefined && typeof values.upvotes !== 'number') {
      values.upvotes = Number(values.upvotes);
    }
    if (values.downvotes !== undefined && typeof values.downvotes !== 'number') {
      values.downvotes = Number(values.downvotes);
    }
    if (values.commentCount !== undefined && typeof values.commentCount !== 'number') {
      values.commentCount = Number(values.commentCount);
    }
    if (values.impressions !== undefined && typeof values.impressions !== 'number') {
      values.impressions = Number(values.impressions);
    }

    const entity = {
      ...appCardEntity,
      ...values,
    };

    if (isNew) {
      dispatch(createEntity(entity));
    } else {
      dispatch(updateEntity(entity));
    }
  };

  const defaultValues = () =>
    isNew
      ? {
          addedDate: displayDefaultDateTime(),
        }
      : {
          ...appCardEntity,
          addedDate: convertDateTimeFromServer(appCardEntity.addedDate),
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="gatewayApp.appCard.home.createOrEditLabel" data-cy="AppCardCreateUpdateHeading">
            <Translate contentKey="gatewayApp.appCard.home.createOrEditLabel">Create or edit a AppCard</Translate>
          </h2>
        </Col>
      </Row>
      <Row className="justify-content-center">
        <Col md="8">
          {loading ? (
            <p>Loading...</p>
          ) : (
            <ValidatedForm mode="all" defaultValues={defaultValues()} onSubmit={saveEntity}>
              {!isNew && (
                <ValidatedField
                  name="id"
                  required
                  readOnly
                  id="app-card-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('gatewayApp.appCard.title')}
                id="app-card-title"
                name="title"
                data-cy="title"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.description')}
                id="app-card-description"
                name="description"
                data-cy="description"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  maxLength: { value: 280, message: translate('entity.validation.maxlength', { max: 280 }) },
                }}
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.classification')}
                id="app-card-classification"
                name="classification"
                data-cy="classification"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField label={translate('gatewayApp.appCard.tags')} id="app-card-tags" name="tags" data-cy="tags" type="text" />
              <ValidatedField
                label={translate('gatewayApp.appCard.internal')}
                id="app-card-internal"
                name="internal"
                data-cy="internal"
                check
                type="checkbox"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.serviceKey')}
                id="app-card-serviceKey"
                name="serviceKey"
                data-cy="serviceKey"
                type="text"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.developerName')}
                id="app-card-developerName"
                name="developerName"
                data-cy="developerName"
                type="text"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.developerAvatarUrl')}
                id="app-card-developerAvatarUrl"
                name="developerAvatarUrl"
                data-cy="developerAvatarUrl"
                type="text"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.coverImageUrl')}
                id="app-card-coverImageUrl"
                name="coverImageUrl"
                data-cy="coverImageUrl"
                type="text"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.targetUrl')}
                id="app-card-targetUrl"
                name="targetUrl"
                data-cy="targetUrl"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.repoUrl')}
                id="app-card-repoUrl"
                name="repoUrl"
                data-cy="repoUrl"
                type="text"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.appStoreUrl')}
                id="app-card-appStoreUrl"
                name="appStoreUrl"
                data-cy="appStoreUrl"
                type="text"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.menuLinks')}
                id="app-card-menuLinks"
                name="menuLinks"
                data-cy="menuLinks"
                type="textarea"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.addedDate')}
                id="app-card-addedDate"
                name="addedDate"
                data-cy="addedDate"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.setupMinutes')}
                id="app-card-setupMinutes"
                name="setupMinutes"
                data-cy="setupMinutes"
                type="text"
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.upvotes')}
                id="app-card-upvotes"
                name="upvotes"
                data-cy="upvotes"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  validate: v => isNumber(v) || translate('entity.validation.number'),
                }}
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.downvotes')}
                id="app-card-downvotes"
                name="downvotes"
                data-cy="downvotes"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  validate: v => isNumber(v) || translate('entity.validation.number'),
                }}
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.commentCount')}
                id="app-card-commentCount"
                name="commentCount"
                data-cy="commentCount"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  validate: v => isNumber(v) || translate('entity.validation.number'),
                }}
              />
              <ValidatedField
                label={translate('gatewayApp.appCard.impressions')}
                id="app-card-impressions"
                name="impressions"
                data-cy="impressions"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  validate: v => isNumber(v) || translate('entity.validation.number'),
                }}
              />
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/app-card" replace variant="info">
                <FontAwesomeIcon icon="arrow-left" />
                &nbsp;
                <span className="d-none d-md-inline">
                  <Translate contentKey="entity.action.back">Back</Translate>
                </span>
              </Button>
              &nbsp;
              <Button variant="primary" id="save-entity" data-cy="entityCreateSaveButton" type="submit" disabled={updating}>
                <FontAwesomeIcon icon="save" />
                &nbsp;
                <Translate contentKey="entity.action.save">Save</Translate>
              </Button>
            </ValidatedForm>
          )}
        </Col>
      </Row>
    </div>
  );
};

export default AppCardUpdate;
