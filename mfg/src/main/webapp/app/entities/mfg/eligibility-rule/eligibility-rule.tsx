import React, { useEffect, useState } from 'react';
import { Button, Table } from 'react-bootstrap';
import { JhiItemCount, JhiPagination, Translate, getPaginationState } from 'react-jhipster';
import { Link, useLocation, useNavigate } from 'react-router';

import { faSort, faSortDown, faSortUp } from '@fortawesome/free-solid-svg-icons';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { overridePaginationStateWithQueryParams } from 'app/shared/util/entity-utils';
import { ASC, DESC, ITEMS_PER_PAGE, SORT } from 'app/shared/util/pagination.constants';

import { getEntities } from './eligibility-rule.reducer';

export const EligibilityRule = () => {
  const dispatch = useAppDispatch();

  const pageLocation = useLocation();
  const navigate = useNavigate();

  const [paginationState, setPaginationState] = useState(
    overridePaginationStateWithQueryParams(getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id'), pageLocation.search),
  );

  const eligibilityRuleList = useAppSelector(state => state.mfg.eligibilityRule.entities);
  const loading = useAppSelector(state => state.mfg.eligibilityRule.loading);
  const totalItems = useAppSelector(state => state.mfg.eligibilityRule.totalItems);

  const getAllEntities = () => {
    dispatch(
      getEntities({
        page: paginationState.activePage - 1,
        size: paginationState.itemsPerPage,
        sort: `${paginationState.sort},${paginationState.order}`,
      }),
    );
  };

  const sortEntities = () => {
    getAllEntities();
    const endURL = `?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`;
    if (pageLocation.search !== endURL) {
      navigate(`${pageLocation.pathname}${endURL}`);
    }
  };

  useEffect(() => {
    sortEntities();
  }, [paginationState.activePage, paginationState.order, paginationState.sort]);

  useEffect(() => {
    const params = new URLSearchParams(pageLocation.search);
    const page = params.get('page');
    const sort = params.get(SORT);
    if (page && sort) {
      const sortSplit = sort.split(',');
      setPaginationState({
        ...paginationState,
        activePage: +page,
        sort: sortSplit[0],
        order: sortSplit[1],
      });
    }
  }, [pageLocation.search]);

  const sort = p => () => {
    setPaginationState({
      ...paginationState,
      order: paginationState.order === ASC ? DESC : ASC,
      sort: p,
    });
  };

  const handlePagination = currentPage =>
    setPaginationState({
      ...paginationState,
      activePage: currentPage,
    });

  const handleSyncList = () => {
    sortEntities();
  };

  const getSortIconByFieldName = (fieldName: string) => {
    const sortFieldName = paginationState.sort;
    const { order } = paginationState;
    if (sortFieldName !== fieldName) {
      return faSort;
    }
    return order === ASC ? faSortUp : faSortDown;
  };

  return (
    <div>
      <h2 id="eligibility-rule-heading" data-cy="EligibilityRuleHeading">
        <Translate contentKey="mfgApp.mfgEligibilityRule.home.title">Eligibility Rules</Translate>
        <div className="d-flex justify-content-end">
          <Button className="me-2" variant="info" onClick={handleSyncList} disabled={loading}>
            <FontAwesomeIcon icon="sync" spin={loading} />{' '}
            <Translate contentKey="mfgApp.mfgEligibilityRule.home.refreshListLabel">Refresh List</Translate>
          </Button>
          <Link
            to="/mfg/eligibility-rule/new"
            className="btn btn-primary jh-create-entity"
            id="jh-create-entity"
            data-cy="entityCreateButton"
          >
            <FontAwesomeIcon icon="plus" />
            &nbsp;
            <Translate contentKey="mfgApp.mfgEligibilityRule.home.createLabel">Create new Eligibility Rule</Translate>
          </Link>
        </div>
      </h2>
      <div className="table-responsive">
        {eligibilityRuleList?.length > 0 ? (
          <Table responsive>
            <thead>
              <tr>
                <th className="hand" onClick={sort('id')}>
                  <Translate contentKey="mfgApp.mfgEligibilityRule.id">ID</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('id')} />
                </th>
                <th className="hand" onClick={sort('kind')}>
                  <Translate contentKey="mfgApp.mfgEligibilityRule.kind">Kind</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('kind')} />
                </th>
                <th className="hand" onClick={sort('textEn')}>
                  <Translate contentKey="mfgApp.mfgEligibilityRule.textEn">Text En</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('textEn')} />
                </th>
                <th className="hand" onClick={sort('textAr')}>
                  <Translate contentKey="mfgApp.mfgEligibilityRule.textAr">Text Ar</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('textAr')} />
                </th>
                <th>
                  <Translate contentKey="mfgApp.mfgEligibilityRule.offer">Offer</Translate> <FontAwesomeIcon icon="sort" />
                </th>
                <th>
                  <Translate contentKey="mfgApp.mfgEligibilityRule.cardProduct">Card Product</Translate> <FontAwesomeIcon icon="sort" />
                </th>
                <th>
                  <Translate contentKey="mfgApp.mfgEligibilityRule.programme">Programme</Translate> <FontAwesomeIcon icon="sort" />
                </th>
                <th />
              </tr>
            </thead>
            <tbody>
              {eligibilityRuleList.map(eligibilityRule => (
                <tr key={`entity-${eligibilityRule.id}`} data-cy="entityTable">
                  <td>
                    <Button as={Link as any} to={`/mfg/eligibility-rule/${eligibilityRule.id}`} variant="link" size="sm">
                      {eligibilityRule.id}
                    </Button>
                  </td>
                  <td>
                    <Translate contentKey={`mfgApp.EligibilityKind.${eligibilityRule.kind}`} />
                  </td>
                  <td>{eligibilityRule.textEn}</td>
                  <td>{eligibilityRule.textAr}</td>
                  <td>
                    {eligibilityRule.offer ? <Link to={`/mfg/offer/${eligibilityRule.offer.id}`}>{eligibilityRule.offer.id}</Link> : ''}
                  </td>
                  <td>
                    {eligibilityRule.cardProduct ? (
                      <Link to={`/mfg/card-product/${eligibilityRule.cardProduct.id}`}>{eligibilityRule.cardProduct.id}</Link>
                    ) : (
                      ''
                    )}
                  </td>
                  <td>
                    {eligibilityRule.programme ? (
                      <Link to={`/mfg/membership-programme/${eligibilityRule.programme.id}`}>{eligibilityRule.programme.id}</Link>
                    ) : (
                      ''
                    )}
                  </td>
                  <td className="text-end">
                    <div className="btn-group flex-btn-group-container">
                      <Button
                        as={Link as any}
                        to={`/mfg/eligibility-rule/${eligibilityRule.id}`}
                        variant="info"
                        size="sm"
                        data-cy="entityDetailsButton"
                      >
                        <FontAwesomeIcon icon="eye" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.view">View</Translate>
                        </span>
                      </Button>
                      <Button
                        as={Link as any}
                        to={`/mfg/eligibility-rule/${eligibilityRule.id}/edit?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`}
                        variant="primary"
                        size="sm"
                        data-cy="entityEditButton"
                      >
                        <FontAwesomeIcon icon="pencil-alt" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.edit">Edit</Translate>
                        </span>
                      </Button>
                      <Button
                        onClick={() =>
                          (globalThis.location.href = `/mfg/eligibility-rule/${eligibilityRule.id}/delete?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`)
                        }
                        variant="danger"
                        size="sm"
                        data-cy="entityDeleteButton"
                      >
                        <FontAwesomeIcon icon="trash" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.delete">Delete</Translate>
                        </span>
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </Table>
        ) : (
          !loading && (
            <div className="alert alert-warning">
              <Translate contentKey="mfgApp.mfgEligibilityRule.home.notFound">No Eligibility Rules found</Translate>
            </div>
          )
        )}
      </div>
      {totalItems ? (
        <div className={eligibilityRuleList && eligibilityRuleList.length > 0 ? '' : 'd-none'}>
          <div className="justify-content-center d-flex">
            <JhiItemCount page={paginationState.activePage} total={totalItems} itemsPerPage={paginationState.itemsPerPage} i18nEnabled />
          </div>
          <div className="justify-content-center d-flex">
            <JhiPagination
              activePage={paginationState.activePage}
              onSelect={handlePagination}
              maxButtons={5}
              itemsPerPage={paginationState.itemsPerPage}
              totalItems={totalItems}
            />
          </div>
        </div>
      ) : (
        ''
      )}
    </div>
  );
};

export default EligibilityRule;
