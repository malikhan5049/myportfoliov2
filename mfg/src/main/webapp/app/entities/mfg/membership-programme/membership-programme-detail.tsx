import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './membership-programme.reducer';

export const MembershipProgrammeDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const membershipProgrammeEntity = useAppSelector(state => state.mfg.membershipProgramme.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="membershipProgrammeDetailsHeading">
          <Translate contentKey="mfgApp.mfgMembershipProgramme.detail.title">MembershipProgramme</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{membershipProgrammeEntity.id}</dd>
          <dt>
            <span id="name">
              <Translate contentKey="mfgApp.mfgMembershipProgramme.name">Name</Translate>
            </span>
          </dt>
          <dd>{membershipProgrammeEntity.name}</dd>
          <dt>
            <span id="price">
              <Translate contentKey="mfgApp.mfgMembershipProgramme.price">Price</Translate>
            </span>
          </dt>
          <dd>{membershipProgrammeEntity.price}</dd>
          <dt>
            <span id="renewalPeriod">
              <Translate contentKey="mfgApp.mfgMembershipProgramme.renewalPeriod">Renewal Period</Translate>
            </span>
          </dt>
          <dd>{membershipProgrammeEntity.renewalPeriod}</dd>
          <dt>
            <span id="affiliateUrl">
              <Translate contentKey="mfgApp.mfgMembershipProgramme.affiliateUrl">Affiliate Url</Translate>
            </span>
          </dt>
          <dd>{membershipProgrammeEntity.affiliateUrl}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/membership-programme" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/membership-programme/${membershipProgrammeEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default MembershipProgrammeDetail;
