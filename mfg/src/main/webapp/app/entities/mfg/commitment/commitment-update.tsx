import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { CommitmentKind } from 'app/shared/model/enumerations/commitment-kind.model';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './commitment.reducer';

export const CommitmentUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const commitmentEntity = useAppSelector(state => state.mfg.commitment.entity);
  const loading = useAppSelector(state => state.mfg.commitment.loading);
  const updating = useAppSelector(state => state.mfg.commitment.updating);
  const updateSuccess = useAppSelector(state => state.mfg.commitment.updateSuccess);
  const commitmentKindValues = Object.keys(CommitmentKind);

  const handleClose = () => {
    navigate(`/mfg/commitment${location.search}`);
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
    values.startsAt = convertDateTimeToServer(values.startsAt);
    values.deadline = convertDateTimeToServer(values.deadline);
    if (values.budgetAmount !== undefined && typeof values.budgetAmount !== 'number') {
      values.budgetAmount = Number(values.budgetAmount);
    }

    const entity = {
      ...commitmentEntity,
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
          startsAt: displayDefaultDateTime(),
          deadline: displayDefaultDateTime(),
        }
      : {
          kind: 'PLAN',
          ...commitmentEntity,
          startsAt: convertDateTimeFromServer(commitmentEntity.startsAt),
          deadline: convertDateTimeFromServer(commitmentEntity.deadline),
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgCommitment.home.createOrEditLabel" data-cy="CommitmentCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgCommitment.home.createOrEditLabel">Create or edit a Commitment</Translate>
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
                  id="commitment-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgCommitment.userKey')}
                id="commitment-userKey"
                name="userKey"
                data-cy="userKey"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField label={translate('mfgApp.mfgCommitment.kind')} id="commitment-kind" name="kind" data-cy="kind" type="select">
                {commitmentKindValues.map(commitmentKind => (
                  <option value={commitmentKind} key={commitmentKind}>
                    {translate(`mfgApp.CommitmentKind.${commitmentKind}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgCommitment.status')}
                id="commitment-status"
                name="status"
                data-cy="status"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgCommitment.startsAt')}
                id="commitment-startsAt"
                name="startsAt"
                data-cy="startsAt"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
              />
              <ValidatedField
                label={translate('mfgApp.mfgCommitment.deadline')}
                id="commitment-deadline"
                name="deadline"
                data-cy="deadline"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
              />
              <ValidatedField label={translate('mfgApp.mfgCommitment.city')} id="commitment-city" name="city" data-cy="city" type="text" />
              <ValidatedField
                label={translate('mfgApp.mfgCommitment.budgetAmount')}
                id="commitment-budgetAmount"
                name="budgetAmount"
                data-cy="budgetAmount"
                type="text"
              />
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/commitment" replace variant="info">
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

export default CommitmentUpdate;
