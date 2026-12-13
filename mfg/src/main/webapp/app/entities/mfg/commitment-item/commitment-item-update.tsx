import React, { useEffect } from 'react';
import { Button, Col, FormText, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities as getCommitments } from 'app/entities/mfg/commitment/commitment.reducer';
import { getEntities as getOffers } from 'app/entities/mfg/offer/offer.reducer';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './commitment-item.reducer';

export const CommitmentItemUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const commitments = useAppSelector(state => state.mfg.commitment.entities);
  const offers = useAppSelector(state => state.mfg.offer.entities);
  const commitmentItemEntity = useAppSelector(state => state.mfg.commitmentItem.entity);
  const loading = useAppSelector(state => state.mfg.commitmentItem.loading);
  const updating = useAppSelector(state => state.mfg.commitmentItem.updating);
  const updateSuccess = useAppSelector(state => state.mfg.commitmentItem.updateSuccess);

  const handleClose = () => {
    navigate(`/mfg/commitment-item${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }

    dispatch(getCommitments({}));
    dispatch(getOffers({}));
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
    if (values.plannedAmount !== undefined && typeof values.plannedAmount !== 'number') {
      values.plannedAmount = Number(values.plannedAmount);
    }
    values.resolvedAt = convertDateTimeToServer(values.resolvedAt);

    const entity = {
      ...commitmentItemEntity,
      ...values,
      commitment: commitments.find(it => it.id.toString() === values.commitment?.toString()),
      offer: offers.find(it => it.id.toString() === values.offer?.toString()),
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
          resolvedAt: displayDefaultDateTime(),
        }
      : {
          ...commitmentItemEntity,
          resolvedAt: convertDateTimeFromServer(commitmentItemEntity.resolvedAt),
          commitment: commitmentItemEntity?.commitment?.id,
          offer: commitmentItemEntity?.offer?.id,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgCommitmentItem.home.createOrEditLabel" data-cy="CommitmentItemCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgCommitmentItem.home.createOrEditLabel">Create or edit a CommitmentItem</Translate>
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
                  id="commitment-item-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgCommitmentItem.plannedAmount')}
                id="commitment-item-plannedAmount"
                name="plannedAmount"
                data-cy="plannedAmount"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgCommitmentItem.outcome')}
                id="commitment-item-outcome"
                name="outcome"
                data-cy="outcome"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgCommitmentItem.resolvedAt')}
                id="commitment-item-resolvedAt"
                name="resolvedAt"
                data-cy="resolvedAt"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
              />
              <ValidatedField
                id="commitment-item-commitment"
                name="commitment"
                data-cy="commitment"
                label={translate('mfgApp.mfgCommitmentItem.commitment')}
                type="select"
                required
              >
                <option value="" key="0" />
                {commitments
                  ? commitments.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <FormText>
                <Translate contentKey="entity.validation.required">This field is required.</Translate>
              </FormText>
              <ValidatedField
                id="commitment-item-offer"
                name="offer"
                data-cy="offer"
                label={translate('mfgApp.mfgCommitmentItem.offer')}
                type="select"
              >
                <option value="" key="0" />
                {offers
                  ? offers.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/commitment-item" replace variant="info">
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

export default CommitmentItemUpdate;
