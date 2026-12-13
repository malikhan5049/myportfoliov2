import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import { createEntity, getEntity, reset, updateEntity } from './membership-programme.reducer';

export const MembershipProgrammeUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const membershipProgrammeEntity = useAppSelector(state => state.mfg.membershipProgramme.entity);
  const loading = useAppSelector(state => state.mfg.membershipProgramme.loading);
  const updating = useAppSelector(state => state.mfg.membershipProgramme.updating);
  const updateSuccess = useAppSelector(state => state.mfg.membershipProgramme.updateSuccess);

  const handleClose = () => {
    navigate(`/mfg/membership-programme${location.search}`);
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
    if (values.price !== undefined && typeof values.price !== 'number') {
      values.price = Number(values.price);
    }

    const entity = {
      ...membershipProgrammeEntity,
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
      ? {}
      : {
          ...membershipProgrammeEntity,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgMembershipProgramme.home.createOrEditLabel" data-cy="MembershipProgrammeCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgMembershipProgramme.home.createOrEditLabel">Create or edit a MembershipProgramme</Translate>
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
                  id="membership-programme-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgMembershipProgramme.name')}
                id="membership-programme-name"
                name="name"
                data-cy="name"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgMembershipProgramme.price')}
                id="membership-programme-price"
                name="price"
                data-cy="price"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgMembershipProgramme.renewalPeriod')}
                id="membership-programme-renewalPeriod"
                name="renewalPeriod"
                data-cy="renewalPeriod"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgMembershipProgramme.affiliateUrl')}
                id="membership-programme-affiliateUrl"
                name="affiliateUrl"
                data-cy="affiliateUrl"
                type="text"
              />
              <Button
                as={Link as any}
                id="cancel-save"
                data-cy="entityCreateCancelButton"
                to="/mfg/membership-programme"
                replace
                variant="info"
              >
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

export default MembershipProgrammeUpdate;
